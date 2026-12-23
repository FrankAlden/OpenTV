// Windows update candidate. The main process owns every URL, file and privileged action.
// Platform code receives only values produced by selectRelease; renderer supplies no URL/path.
export function createUpdatePolicy() {
  const repo="https://github.com/FrankAlden/OpenTV";
  const api="https://api.github.com/repos/FrankAlden/OpenTV/releases";
  const parse=v=>{const t=/^(0|[1-9]\d{0,4})\.(0|[1-9]\d{0,4})\.(0|[1-9]\d{0,4})$/.exec(v||"");return t&&t.slice(1).every(x=>Number(x)<=65535)?t.slice(1).map(Number):null};
  const cmp=(a,b)=>{const x=parse(a),y=parse(b);if(!x||!y)throw Error("Invalid version");for(let i=0;i<3;i++)if(x[i]!==y[i])return x[i]-y[i];return 0};
  const maxBytes=512*1024*1024;
  function selectRelease(rows,here){
    if(!Array.isArray(rows)||!parse(here))throw Error("Invalid release response");
    let best=null;
    for(const r of rows){
      if(!r||r.draft!==false||r.prerelease!==false||typeof r.tag_name!=="string"||!r.tag_name.startsWith("v"))continue;
      const tag=r.tag_name,v=tag.slice(1),page=repo+"/releases/tag/"+tag;
      if(!parse(v)||r.html_url!==page||cmp(v,here)<=0||best&&cmp(v,best.version)<=0)continue;
      const name="OpenTV-v"+v+"-Windows-x64-Setup.exe",url=repo+"/releases/download/"+tag+"/"+name;
      const matches=Array.isArray(r.assets)?r.assets.filter(a=>a?.name===name):[];
      const a=matches.length===1?matches[0]:null,asset=a&&a.state==="uploaded"&&a.browser_download_url===url&&
        /^sha256:[0-9a-f]{64}$/i.test(a.digest||"")&&Number.isSafeInteger(a.size)&&a.size>0&&a.size<=maxBytes ?
        {name,url,bytes:a.size,hash:a.digest.slice(7).toLowerCase()}:null;
      const notes=String(r.body??"").replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f\u202a-\u202e\u2066-\u2069]/g,"").trim().slice(0,1000);
      best={version:v,page,notes:notes||"本次发布未附更新说明。",asset};
    }
    return best;
  }
  function redirectURL(base,value){
    const u=new URL(value,base);
    if(u.protocol!=="https:"||u.port||u.username||u.password||!["release-assets.githubusercontent.com","objects.githubusercontent.com"].includes(u.hostname))throw Error("Non-release CDN");
    return u.href;
  }
  async function handle({here,available,canInstall,ask,download,install,open,inform,manual}){
    let release;
    try {release=selectRelease(await available(),here)} catch {if(manual)await inform("暂时无法检查更新。请稍后重试。");return "offline"}
    if(!release){if(manual)await inform("未发现更新版本。");return "current"}
    let eligible=false;
    if(release.asset) try {eligible=await canInstall()}catch{}
    const decision=await ask(release,eligible);
    if(decision==="page"){await open(release.page); return "page"}
    if(decision!=="install"||!eligible)return "later";
    let item;
    try{item=await download(release.asset);await install(item,release);return "started"}
    catch{await inform("更新未安装。安装包的下载、完整性或发布者验证未通过；原版本和资料未改动。");return "rejected"}
    finally{if(item)await item.clean().catch(()=>{})}
  }
  return {repo,api,parse,cmp,selectRelease,redirectURL,handle};
}

export function startWindowsUpdates(electron,req,policy,getWindow){
  const fs=req("node:fs/promises"),os=req("node:os"),path=req("node:path"),crypto=req("node:crypto"),cp=req("node:child_process");
  const ses=electron.session.fromPartition("opentv-release-check");
  const askBox=(opts)=>{const win=getWindow();return win&&!win.isDestroyed()?electron.dialog.showMessageBox(win,opts):electron.dialog.showMessageBox(opts)};
  const inform=message=>askBox({type:"info",title:"OpenTV 更新",message,buttons:["确定"]});
  const options=(timeout)=>({credentials:"omit",redirect:"manual",cache:"no-store",signal:AbortSignal.timeout(timeout),headers:{"User-Agent":"OpenTV-Windows-Update","Accept":"application/vnd.github+json"}});
  async function available(){
    const rows=[];for(let page=1;page<=3;page++){const r=await ses.fetch(policy.api+"?per_page=50&page="+page,options(7000));
      if(r.status!==200)throw Error("Release service offline");const chunks=[];let bytes=0;
      for await(const chunk of r.body){bytes+=chunk.length;if(bytes>2*1024*1024)throw Error("Metadata too large");chunks.push(Buffer.from(chunk))}
      const items=JSON.parse(Buffer.concat(chunks).toString("utf8"));if(!Array.isArray(items))throw Error("Invalid release feed");
      rows.push(...items);if(items.length<50)break}
    return rows;
  }
  // The startup copy must itself have a Windows-trusted publisher AND be this project's
  // registered NSIS installation. Never equate an unsigned portable copy with that identity.
  // Only constant local code goes to PowerShell. Data is passed via paths/variables, never interpolated as code.
  const ps="$ErrorActionPreference='Stop'\nfunction Need($condition){if(!$condition){throw 'Rejected Windows update'}}\nfunction Publisher($file){$s=Get-AuthenticodeSignature -LiteralPath $file;Need ($s.Status -eq 'Valid' -and $s.SignerCertificate);$sha=[Security.Cryptography.SHA256]::Create(); try{return [BitConverter]::ToString($sha.ComputeHash($s.SignerCertificate.RawData))} finally{$sha.Dispose()}}\n$app=Get-Item -LiteralPath $env:OTV_UPDATE_APP\n$registry=Get-ItemProperty -LiteralPath 'HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\FrankAlden.OpenTV'\nNeed ($app.Name -ceq 'OpenTV.exe' -and $app.VersionInfo.ProductName -ceq 'OpenTV' -and $app.VersionInfo.FileDescription -ceq 'OpenTV')\nNeed ([IO.Path]::GetFullPath([string]$registry.InstallLocation).TrimEnd('\\') -eq $app.DirectoryName -and $registry.DisplayName -ceq 'OpenTV')\n$identity=Publisher $app.FullName\nif($env:OTV_UPDATE_CHECK -eq 'probe'){Write-Output 'OK';exit 0}\nNeed ($env:OTV_UPDATE_CHECK -eq 'launch')\n$v=$env:OTV_UPDATE_VERSION\nNeed ($v -cmatch '^(0|[1-9][0-9]{0,4})\\.(0|[1-9][0-9]{0,4})\\.(0|[1-9][0-9]{0,4})$' -and [version]$v -gt [version]$app.VersionInfo.ProductVersion)\n$f=Get-Item -LiteralPath $env:OTV_UPDATE_FILE\nNeed (($f.Attributes -band [IO.FileAttributes]::ReparsePoint) -eq 0 -and $f.Name -ceq \"OpenTV-v$v-Windows-x64-Setup.exe\")\n$locked=[IO.File]::Open($f.FullName,[IO.FileMode]::Open,[IO.FileAccess]::Read,[IO.FileShare]::Read)\ntry{\n Need ((Get-FileHash -InputStream $locked -Algorithm SHA256).Hash -eq $env:OTV_UPDATE_HASH)\n Need ((Publisher $f.FullName) -ceq $identity)\n $meta=$f.VersionInfo;Need ($meta.ProductName -ceq 'OpenTV' -and $meta.CompanyName -ceq 'FrankAlden' -and $meta.FileDescription -ceq 'OpenTV 安装程序' -and $meta.ProductVersion -ceq $v)\n $started=Start-Process -FilePath $f.FullName -WorkingDirectory $f.DirectoryName -PassThru\n Need ($started.Id -gt 0)\n Write-Output 'OK'\n}finally{$locked.Dispose()}";
  const powershell=path.join(process.env.SystemRoot||"C:\\Windows","System32","WindowsPowerShell","v1.0","powershell.exe");
  function signer(mode, candidate="",version="",hash=""){
    return new Promise((resolve,reject)=>cp.execFile(powershell,["-NoLogo","-NoProfile","-NonInteractive","-Command",ps],
      {windowsHide:true,timeout:35000,maxBuffer:4096,env:{...process.env,OTV_UPDATE_CHECK:mode,OTV_UPDATE_APP:process.execPath,OTV_UPDATE_FILE:candidate,OTV_UPDATE_VERSION:version,OTV_UPDATE_HASH:hash}},
      (err,out)=>err?reject(Error("Windows publisher validation failed")):resolve(out.trim()==="OK")));
  }
  async function download(asset){
    const dir=await fs.mkdtemp(path.join(os.tmpdir(),"OpenTV-release-")),dest=path.join(dir,asset.name);
    const clean=async()=>{await fs.unlink(dest).catch(()=>{});await fs.rmdir(dir).catch(()=>{})};
    try{
      let url=asset.url,resp;for(let i=0;i<4;i++){const opts=options(180000);opts.headers.Accept="application/octet-stream";resp=await ses.fetch(url,opts);
        if(resp.status===200)break;if(![301,302,303,307,308].includes(resp.status))throw Error("Asset request failed");
        const location=resp.headers.get("location");await resp.body?.cancel().catch(()=>{});if(!location)throw Error("Missing redirect");url=policy.redirectURL(url,location)}
      if(resp?.status!==200)throw Error("Unexpected asset status");let bytes=0;const hash=crypto.createHash("sha256"), file=await fs.open(dest,"wx");
      try{for await(const chunk of resp.body){bytes+=chunk.length;if(bytes>asset.bytes)throw Error("Length mismatch");hash.update(chunk);await file.writeFile(chunk)}}finally{await file.close()}
      if(bytes!==asset.bytes||hash.digest("hex")!==asset.hash)throw Error("Digest mismatch");return {file:dest,clean};
    }catch(e){await clean();throw e}
  }
  let checking=false;
  async function check(manual=false){if(checking)return;checking=true;try{
    await policy.handle({here:electron.app.getVersion(),available,manual,canInstall:()=>signer("probe"),
      ask:async(r,eligible)=>{const detail="当前 v"+electron.app.getVersion()+" → v"+r.version+"\n\n"+r.notes+"\n\n"+
        (eligible?"确认后下载并校验 Windows 安装程序。由你完成安装，保留个人资料。":"此版本不能验证自动覆盖更新；可打开官方发布页手动下载。不会自动下载安装包。");
        const b=await askBox({type:"info",title:"OpenTV 更新",message:"有新版本 v"+r.version,detail,
          buttons:eligible?["暂不更新","下载并更新","查看官方发布页"]:["暂不更新","查看官方发布页"],defaultId:0,cancelId:0});
        return b.response===0?"later":eligible&&b.response===1?"install":"page"},
      download,install:async(i,r)=>{if(!(await signer("launch",i.file,r.version,r.asset.hash)))throw Error("No installer");
        // A running Windows installer owns the executable. Leave it in its private Temp directory for the OS.
        i.clean=async()=>{};electron.app.quit()},open:u=>electron.shell.openExternal(u),inform});
  }finally{checking=false}}
  electron.ipcMain.handle("opentv:check-release",async e=>{const w=getWindow();
    if(!w||e.sender!==w.webContents||e.senderFrame!==e.sender.mainFrame)return;
    const {pathToFileURL}=req("node:url");const local=pathToFileURL(path.join(electron.app.getAppPath(),"out","renderer","index.html")).href;
    if(e.senderFrame.url.split("#")[0]!==local)return;await check(true)});
  const t=setTimeout(()=>{void check(false).catch(()=>{})},2000);t.unref?.();
}
