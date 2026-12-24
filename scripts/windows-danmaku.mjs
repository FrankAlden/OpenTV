export async function roomId(title,year,label,index){
  const name=String(title??"").normalize("NFKC").toLowerCase().replace(/\s+/gu,"");
  const y=String(year??"").trim().match(/^([12]\d{3})年?$/)?.[1]??"";
  const n=String(label??"").trim().normalize("NFKC").match(/^(?:第|ep?|episode)?\s*0*(\d{1,4})(?:\s*[集话期]|\b|$)/i);
  const key=["opentv:1",name,y,n?Number(n[1]):index+1].join("\n");
  const hash=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(key));
  return Array.from(new Uint8Array(hash),b=>b.toString(16).padStart(2,"0")).join("");
}

export function arrange(rows,width,height,measure){
  const size=Math.min(36,Math.max(17,height/28));
  const free=Array(Math.min(9,Math.max(1,Math.floor(height*.45/(size*1.45))))).fill(0);
  const speed=width/7500;
  const placed=[];
  for(const row of [...rows].sort((a,b)=>a.ms-b.ms)){
    const lane=free.indexOf(Math.min(...free));
    if(row.ms<free[lane])continue;
    const w=measure(row.message);
    free[lane]=row.ms+(w+size*1.5)/speed;
    placed.push({...row,y:(lane+1.1)*size*1.45,end:row.ms+(width+w)/speed});
  }
  return placed;
}

export function attachComments(art,title,year,label,index,makeRoom,layout){
  const {$player:root,$controlsRight:controls,$video:video}=art.template;
  const canvas=document.createElement("canvas"),ctx=canvas.getContext("2d");
  canvas.style.cssText="position:absolute;inset:0;width:100%;height:100%;pointer-events:none;z-index:12";
  root.append(canvas);
  const create=(tag,text,parent)=>{
    const e=document.createElement(tag);e.textContent=text;parent.append(e);return e;
  };
  const button=(name,parent)=>{
    const e=create("button",name,parent);
    e.type="button";
    e.style.cssText="background:#234456;color:white;font:600 14px sans-serif;border:none;border-radius:7px;cursor:pointer;padding:8px 12px;white-space:nowrap";
    return e;
  };
  const opener=button("弹幕",controls);
  controls.prepend(opener);
  opener.style.margin="0 6px";
  const box=create("section","",root);
  box.style.cssText="position:absolute;z-index:120;bottom:58px;right:14px;width:min(395px,95%);max-height:calc(100% - 76px);overflow:auto;box-sizing:border-box;background:#0d1b29f7;border:1px solid #446071;border-radius:14px;padding:16px;color:white;display:none;line-height:1.6;font:14px/1.6 sans-serif;user-select:text";
  const row=()=>{const r=create("div","",box);r.style.cssText="display:flex;align-items:center;gap:9px;margin:6px 0;flex-wrap:wrap";return r};
  const head=row(),toggle=button("开启弹幕",head),status=create("span","",head),close=button("关闭面板",head);
  close.style.marginLeft="auto";
  const notice=create("p","开启后按片名、年份和集数生成房间标识。发送内容和时间点对同集观众公开，请勿发送隐私或广告。",box);
  notice.style.cssText="color:#bdcedd;margin:10px 0";
  const compose=row(),field=create("input","",compose),send=button("公开发送",compose);
  field.placeholder="发一条弹幕，最多 60 字";field.maxLength=60;
  field.style.cssText="flex:1;min-width:120px;padding:9px;border:1px solid #568083;border-radius:6px;color:white;background:#182737;font-size:14px";
  send.style.background="#126b5a";
  const options=row(),alpha=create("input","",options);
  options.prepend(document.createTextNode("透明度"));
  alpha.type="range";alpha.min="30";alpha.max="100";alpha.value=localStorage.getItem("dm:alpha")||"85";alpha.style.width="86px";
  const timing=create("select","",options);
  timing.style.cssText="background:#193343;color:white;padding:6px;border-radius:6px";
  for(const t of [-5,-2,0,2,5])create("option",t===0?"同步":(t<0?"提前":"延后")+Math.abs(t)+" 秒",timing).value=String(t);
  timing.value="0";
  const undo=button("撤回上一条",options);
  const flags=row(),select=create("select","",flags),flag=button("举报并隐藏",flags);
  select.style.cssText="flex:1;min-width:0;background:#183244;color:white;padding:6px;border-radius:6px";
  const msg=create("div","",box);msg.style.color="#91f9d6";msg.setAttribute("role","status");
  let enabled=localStorage.getItem("dm:enabled")==="1",dead=false,room="",rows=[],placed=[],timer,sequence=0,frame=0;
  const muted=new Set(),abort=new AbortController();
  const secretKey=()=>"dm:mine:"+room;
  function redraw(){
    cancelAnimationFrame(frame);
    ctx.clearRect(0,0,canvas.width,canvas.height);
    if(!enabled||!placed.length||video.ended||!video.readyState)return;
    const now=video.currentTime*1000-Number(timing.value)*1000;
    for(const p of placed){
      if(p.ms>now)break;
      if(now>p.end)continue;
      const x=canvas.width*(1-(now-p.ms)/7500);
      ctx.fillStyle=p.id===mine()?"#80f0cd":"white";
      ctx.strokeText(p.message,x,p.y);ctx.fillText(p.message,x,p.y);
    }
    if(!video.paused&&!dead)frame=requestAnimationFrame(redraw);
  }
  function mine(){return Number(localStorage.getItem(secretKey())?.split(":")[0]);}
  function resize(){
    canvas.width=Math.max(1,root.clientWidth);canvas.height=Math.max(1,root.clientHeight);
    ctx.font="bold "+Math.min(36,Math.max(17,canvas.height/28))+"px sans-serif";
    ctx.lineWidth=3;ctx.lineJoin="round";ctx.strokeStyle="#000c";
    placed=layout(rows.filter(p=>!muted.has(p.id)),canvas.width,canvas.height,s=>ctx.measureText(s).width);
    redraw();
  }
  function refresh(){
    const prior=select.value;
    select.replaceChildren();
    create("option","选择要举报的弹幕",select).value="";
    for(const p of [...rows].reverse())if(!muted.has(p.id))create("option",p.message,select).value=p.id;
    select.value=prior;
    undo.disabled=!mine();undo.style.opacity=mine()?1:.5;
    status.textContent=enabled?rows.length+" 条":"已关闭";
    resize();
  }
  async function request(body){
    const response=await fetch("https://opentv-danmaku.wholebadger.chatgpt.site/v1/rooms/"+room,{
      method:body?"POST":"GET",body:body?JSON.stringify(body):undefined,
      headers:body?{"Content-Type":"application/json",Accept:"application/json"}:{Accept:"application/json"},credentials:"omit",redirect:"error",
      signal:AbortSignal.any([abort.signal,AbortSignal.timeout(9000)])
    });
    if(!response.ok)throw Error(response.status===429?"请勿重复或频繁发送":response.status===400?"请检查文字，不支持链接等内容":"未能连接弹幕服务");
    return response.json();
  }
  async function sync(){
    clearTimeout(timer);
    const ticket=++sequence;
    if(!enabled||dead||!room)return;
    try{
      const data=await request();
      if(ticket!==sequence||dead)return;
      rows=data.items.slice(-1000).filter(p=>typeof p.message==="string"&&p.message.length<=60&&Number.isSafeInteger(p.ms)&&p.ms>=0&&p.id>0);
      refresh();
    }catch{if(ticket===sequence)status.textContent="离线，稍后重试";}
    if(ticket===sequence&&!dead&&enabled)timer=setTimeout(sync,15000);
  }
  function update(){
    opener.style.color=enabled?"#87f6db":"#fff";
    toggle.textContent=enabled?"关闭弹幕":"开启弹幕";
    for(const r of [compose,options,flags])r.style.display=enabled?"flex":"none";
    rows=[];msg.textContent="";refresh();sync();
  }
  async function write(action){
    if(!enabled||!room||dead)return;
    const [last,old]=localStorage.getItem(secretKey())?.split(":")||[];
    const payload={action};
    if(action==="send"){
      const message=field.value.trim();
      if(!message||video.ended||!video.readyState){msg.textContent="请在播放时输入内容";return;}
      Object.assign(payload,{message,ms:Math.round(video.currentTime*1000),secret:crypto.randomUUID().replaceAll("-","")});
    }else if(action==="remove"){
      if(!last||!confirm("撤回本机在本集的上一条弹幕？"))return;
      Object.assign(payload,{id:Number(last),secret:old});
    }else{
      if(!select.value||!confirm("举报并隐藏选中的弹幕？"))return;
      payload.id=Number(select.value);
    }
    send.disabled=true;
    try{
      const result=await request(payload);
      if(action==="send"){localStorage.setItem(secretKey(),result.id+":"+payload.secret);field.value="";msg.textContent="弹幕已发送";}
      if(action==="remove"){localStorage.removeItem(secretKey());msg.textContent="已撤回";}
      if(action==="report"){muted.add(payload.id);msg.textContent="已举报并隐藏";refresh();}
      sync();
    }catch(e){msg.textContent=e.message;}
    finally{send.disabled=false;}
  }
  opener.onclick=e=>{e.stopPropagation();box.style.display=box.style.display==="none"?"block":"none";};
  close.onclick=()=>{box.style.display="none";opener.focus();};
  toggle.onclick=()=>{enabled=!enabled;localStorage.setItem("dm:enabled",enabled?"1":"0");update();};
  send.onclick=()=>write("send");undo.onclick=()=>write("remove");flag.onclick=()=>write("report");
  field.onkeydown=e=>{if(e.key==="Enter"&&!e.isComposing&&!send.disabled){e.preventDefault();write("send");}};
  for(const k of ["keydown","keyup","click","dblclick","pointerdown"])box.addEventListener(k,e=>{e.stopPropagation();if(e.key==="Escape")close.click();});
  alpha.oninput=()=>{canvas.style.opacity=String(Number(alpha.value)/100);localStorage.setItem("dm:alpha",alpha.value);};
  canvas.style.opacity=String(Number(alpha.value)/100);
  timing.onchange=redraw;
  const observer=new ResizeObserver(resize);observer.observe(root);
  for(const k of ["playing","pause","seeked","ended","loadedmetadata"])video.addEventListener(k,redraw,{signal:abort.signal});
  update();
  makeRoom(title,year,label,index).then(id=>{if(!dead){room=id;update();}});
  art.on("destroy",()=>{dead=true;sequence++;abort.abort();clearTimeout(timer);cancelAnimationFrame(frame);observer.disconnect();canvas.remove();box.remove();opener.remove();});
}

export function applyDanmaku(changes){
  const path="out/renderer/assets/index-gjyGiPB_.js",js=changes.get(path);
  const hook="art = createArt(el, { url, referer, accent: settings?.accent });";
  const deps="[episode?.url, referer, settings?.accent]";
  for(const key of [hook,deps])if(js.split(key).length!==2)throw Error("弹幕播放器挂载点不匹配");
  const mount="("+attachComments.toString()+")(art,detail.vod_name,detail.vod_year,episode.name,epIndex,"+roomId.toString()+","+arrange.toString()+");";
  changes.set(path,js.replace(hook,()=>hook+"\n      "+mount).replace(deps,"[episode?.url, referer, settings?.accent, siteKey, vodId, epIndex]"));
}
