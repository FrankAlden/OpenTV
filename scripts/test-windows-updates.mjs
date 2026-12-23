import assert from 'node:assert/strict';
import {createHash} from 'node:crypto';
import {createRequire} from 'node:module';
import {pathToFileURL} from 'node:url';
import {join} from 'node:path';
import {createUpdatePolicy, startWindowsUpdates} from './windows-update-runtime.mjs';
const req=createRequire(import.meta.url), p=createUpdatePolicy(), bytes=Buffer.from('inert offline fixture, never executable');
const hash=createHash('sha256').update(bytes).digest('hex');
function release(v){let name='OpenTV-v'+v+'-Windows-x64-Setup.exe';return {draft:false,prerelease:false,tag_name:'v'+v,html_url:p.repo+'/releases/tag/v'+v,body:'更新说明：改进体验。',assets:[{state:'uploaded',name,size:bytes.length,digest:'sha256:'+hash,browser_download_url:p.repo+'/releases/download/v'+v+'/'+name}]}}
const good=release('0.2.0'), fake=structuredClone(good);fake.assets[0].browser_download_url='http://bad.invalid/not-used';
assert.equal(p.selectRelease([good],'0.2.0'),null);assert.equal(p.selectRelease([good],'0.3.0'),null);
assert.equal(p.selectRelease([release('0.10.1'),release('0.9.9')],'0.2.0').version,'0.10.1');
assert.equal(p.selectRelease([{...good,tag_name:'mobile-v0.2.0'}, {...good,draft:true},{...good,prerelease:true}, {...good,html_url:'https://bad.invalid'}],'0.1.3'),null);
assert.equal(p.selectRelease([fake],'0.1.3').asset,null);
assert.equal(p.selectRelease([{...good,assets:[...good.assets,...good.assets]}],'0.1.3').asset,null);
assert.equal(p.selectRelease([{...good,assets:[{...good.assets[0],digest:null}]}],'0.1.3').asset,null);
assert.equal(p.selectRelease([release('0.02.0')],'0.1.3'),null);
for(const u of ['http://objects.githubusercontent.com/f','https://release-assets.githubusercontent.com:444/f','https://good@objects.githubusercontent.com/f','https://example.org/f'])assert.throws(()=>p.redirectURL('https://github.com',u));
assert.equal(p.redirectURL('https://github.com','https://release-assets.githubusercontent.com/a'),'https://release-assets.githubusercontent.com/a');
let count=0;
async function run({signed=false,response=0,bad=false,signOK=true,wrongFrame=false,netFail=false,empty=false,asset=good}){
 const trace={prompts:[],visits:[],opened:[],checks:[],quit:0};
 const root=process.cwd(), frame={url:pathToFileURL(join(root,'out','renderer','index.html')).href+'#/search'},wc={mainFrame:frame};
 let handler;
 const fakeSession={async fetch(u,opts){trace.visits.push(u);assert.equal(opts.credentials,'omit');assert.equal(opts.redirect,'manual');
  if(u.startsWith(p.api+'?')){if(netFail)throw Error('offline');return new Response(JSON.stringify(empty?[]:[asset]))}
  if(u===good.assets[0].browser_download_url)return new Response(null,{status:302,headers:{location:'https://release-assets.githubusercontent.com/test'}});
  if(u==='https://release-assets.githubusercontent.com/test')return new Response(bad?Buffer.from('modified bytes'):bytes);
  throw Error('unexpected URL')
 }};
 const electron={session:{fromPartition:()=>fakeSession},app:{getVersion:()=>'0.1.3',getAppPath:()=>root,quit(){trace.quit++}},ipcMain:{handle(_s,fn){handler=fn}},
 dialog:{async showMessageBox(_w,o){trace.prompts.push(o);return {response}}},shell:{async openExternal(u){trace.opened.push(u)}}};
 // Never run PowerShell or installer from this synthetic harness.
 function bootReq(name){if(name!=='node:child_process')return req(name);return {execFile(file,args,opts,cb){
  assert.ok(file.endsWith('powershell.exe')); assert.ok(!args.includes('-ExecutionPolicy'));
  const e=opts.env,mode=e.OTV_UPDATE_CHECK;trace.checks.push(mode);
  if(mode==='launch'){assert.equal(e.OTV_UPDATE_HASH,hash);assert.equal(e.OTV_UPDATE_VERSION,'0.2.0');assert.deepEqual(req('node:fs').readFileSync(e.OTV_UPDATE_FILE),bytes);trace.file=e.OTV_UPDATE_FILE;cb(signOK?null:Error('invalid signature'),signOK?'OK':'')}
  else cb(signed?null:Error('untrusted original'),signed?'OK':'')
 }}}
 // Disable startup timer inside this harness; tests explicitly invoke the same handler.
 const old=globalThis.setTimeout;globalThis.setTimeout=()=>({unref(){}});try{startWindowsUpdates(electron,bootReq,p,()=>({isDestroyed:()=>false,webContents:wc}))}finally{globalThis.setTimeout=old}
 await handler({sender:wc,senderFrame:wrongFrame?{}:frame});count++;
 if(trace.file){const fs=req('node:fs');if(fs.existsSync(trace.file)){await req('node:fs/promises').unlink(trace.file);await req('node:fs/promises').rmdir(req('node:path').dirname(trace.file))}}
 return trace;
}
let s=await run({});assert.deepEqual(s.checks,['probe']);assert.equal(s.quit,0);assert.equal(s.visits.length,1);
s=await run({response:1});assert.deepEqual(s.opened,[good.html_url]);assert.equal(s.visits.length,1);assert.equal(s.quit,0);assert.equal(s.prompts[0].buttons.includes('下载并更新'),false);
s=await run({signed:true,response:0});assert.deepEqual(s.checks,['probe']);assert.equal(s.visits.length,1);
s=await run({signed:true,response:1,bad:true});assert.deepEqual(s.checks,['probe']);assert.equal(s.quit,0);assert.match(s.prompts.at(-1).message,/未安装/);
s=await run({signed:true,response:1,signOK:false});assert.deepEqual(s.checks,['probe','launch']);assert.equal(s.quit,0);
s=await run({signed:true,response:1});assert.deepEqual(s.checks,['probe','launch']);assert.equal(s.quit,1);assert.equal(s.visits.length,3);
s=await run({signed:true,response:2});assert.deepEqual(s.opened,[good.html_url]);assert.equal(s.visits.length,1);
s=await run({response:1,asset:fake});assert.deepEqual(s.checks,[]);assert.deepEqual(s.opened,[good.html_url]);assert.equal(s.visits.length,1);
s=await run({wrongFrame:true});assert.deepEqual(s.visits,[]);assert.equal(s.quit,0);
s=await run({netFail:true});assert.match(s.prompts[0].message,/无法检查/);
s=await run({empty:true});assert.match(s.prompts[0].message,/未发现/);
console.log('PASS',count,'offline integration scenarios + metadata/channel/version/CDN checks. No external network or installer executed.');