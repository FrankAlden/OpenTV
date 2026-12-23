// Offline smoke of the packaged renderer/IPC in a disposable profile with loopback-only catalog data.
import fs from "node:fs";
import path from "node:path";
import http from "node:http";
import {spawn} from "node:child_process";
import assert from "node:assert/strict";
import {setTimeout as sleep} from "node:timers/promises";
const pkg=path.resolve(process.argv[2]), fixture=fs.mkdtempSync(path.join(path.dirname(pkg),".year-test-"));
for(const folder of ["","locales","resources"]){
 const d=path.join(fixture,folder); if(folder) fs.mkdirSync(d);
 for(const e of fs.readdirSync(path.join(pkg,folder),{withFileTypes:true})) if(e.isFile()) fs.linkSync(path.join(pkg,folder,e.name),path.join(d,e.name));
}
const data=path.join(fixture,"data"); fs.mkdirSync(data);
const classes=[{type_id:"1",type_name:"电影"},{type_id:"2",type_name:"动作片",type_pid:"1"},{type_id:"3",type_name:"喜剧片",type_pid:"1"},{type_id:"4",type_name:"电视剧"}];
const vod=(id,name,year)=>({vod_id:String(id),vod_name:name,vod_year:year,type_name:"动作片",vod_remarks:"测试"});
const pages=[[vod(1,"同名片","2026"),vod(2,"不详片","未知"),vod(3,"早年片","1963")],[vod(4,"同名片","2020"),vod(5,"测试续集","2020年")],[vod(6,"新片","2023")]];
let base,requests=[];let failNext=false;
const server=http.createServer((req,res)=>{
 const u=new URL(req.url,base), pg=Number(u.searchParams.get("pg")||1);
 const year=u.searchParams.get("year"), type=u.searchParams.get("t");
 requests.push([year,type,pg]);
 // Ignores year on purpose. Different category returns different records.
 const list=type==="4"?[vod(41,"测试剧","2025")]:pages[pg-1]??[];
 const body={code:1,class:classes,list,page:pg,pagecount:type==="4"?1:3,total:6};
 res.setHeader("Content-Type","application/json");res.end(JSON.stringify(body));
});
await new Promise(f=>server.listen(0,"127.0.0.1",f));base="http://127.0.0.1:"+server.address().port;
const config={name:"离线年份样本",sites:[{key:"sample",name:"样本",type:"cms",api:base+"/catalog",searchable:1,filterable:1}],home:{sections:[{site:"sample",title:"电影"}]}};
function save(n,v){fs.writeFileSync(path.join(data,n+".json"),JSON.stringify(v));}
save("bundled-sources",true);save("settings",{window:{width:1100,height:700,maximized:false}});save("sources",[{id:"sample",name:config.name,url:base+"/config",kind:"url",enabled:true,lastSync:Date.now(),siteCount:1,raw:config}]);
const portServer=http.createServer();await new Promise(f=>portServer.listen(0,"127.0.0.1",f));const port=portServer.address().port;await new Promise(f=>portServer.close(f));
const app=spawn(path.join(fixture,"OpenTV.exe"),["--remote-debugging-port="+port,"--remote-debugging-address=127.0.0.1","--no-proxy-server","--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE localhost, EXCLUDE 127.0.0.1","--disable-background-networking","--user-data-dir="+data],{cwd:fixture,windowsHide:true,stdio:"ignore"});
let ws,err;app.on("error",e=>err=e);async function wait(label,test,timeout=12000){const end=Date.now()+timeout;while(Date.now()<end){if(err) throw err;if(app.exitCode!==null)throw Error("OpenTV stopped: "+app.exitCode);const v=await test();if(v)return v;await sleep(130)}throw Error("Timed out: "+label)}
try{
 const t=await wait("local window",async()=>{try{return (await (await fetch(base.replace(/:\d+$/,":"+port)+"/json")).json()).find(x=>x.type==="page"&&x.url.startsWith("file:"))}catch{return null}},25000);
 ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise((ok,no)=>{ws.addEventListener("open",ok,{once:true});ws.addEventListener("error",no,{once:true})});let seq=0;const calls=new Map(),exceptions=[];
 ws.addEventListener("message",e=>{const m=JSON.parse(e.data);if(m.method==="Runtime.exceptionThrown") exceptions.push(m.params.exceptionDetails.text);if(calls.has(m.id)){let [ok,no]=calls.get(m.id);calls.delete(m.id);m.error?no(Error(m.error.message)):ok(m.result)}});
 const send=(method,params={})=>new Promise((ok,no)=>{const id=++seq;calls.set(id,[ok,no]);ws.send(JSON.stringify({id,method,params}));});
 await send("Runtime.enable");
 async function ev(expression){const r=await send("Runtime.evaluate",{expression,returnByValue:true,userGesture:true});if(r.exceptionDetails)throw Error(r.exceptionDetails.exception?.description||r.exceptionDetails.text);return r.result.value}
 const year="document.querySelector('select[aria-label=\"年份\"]')", titles="Array.from(document.querySelectorAll('.opentv-catalog-results .vod-card-title'),n=>n.textContent)";
 const waitUI=(label,expr)=>wait(label,()=>ev(expr));
 const select=y=>ev("(()=>{const el="+year+";el.value="+JSON.stringify(y)+";el.dispatchEvent(new Event('change',{bubbles:true}));})()");
 await waitUI("首页入口","Boolean(document.querySelector('.opentv-nav a[href=\"#/search\"]'))");
 await ev("document.querySelector('.opentv-nav a[href=\"#/search\"]').click()");
 await waitUI("电影分类","Array.from(document.querySelectorAll('.cat-card')).some(n=>n.textContent.includes('电影'))");
 await ev("Array.from(document.querySelectorAll('.cat-card')).find(n=>n.textContent.includes('电影')).click()");
 await waitUI("原分类未标年份仍显示",titles+".includes('不详片')");
 assert(await ev("Array.from("+year+".options).some(o=>o.value==='1963')"));
 await select("2020");
 await waitUI("第一页没有匹配但可继续","document.querySelector('.load-more button')?.textContent.includes('加载下一页') && "+titles+".length===0");
 await ev("document.querySelector('.load-more button').click()");
 await waitUI("第 2 页同名片和续集均可见",titles+".length===2 && "+titles+".includes('测试续集')");
 const href=await ev("Array.from(document.querySelectorAll('.opentv-catalog-results .vod-card')).find(n=>n.textContent.includes('同名片')).getAttribute('href')");
 assert(href.endsWith("/4")); // not the 2026 remake
 assert(requests.some(([y,t,p])=>y==="2020"&&t&&p===2));
 await select("1963");await waitUI("旧年份及严格筛选",titles+".length===1 && "+titles+"[0]==='早年片'");
 await select("");await waitUI("还原全部年份",titles+".includes('不详片')");
 await select("2020");await ev("Array.from(document.querySelectorAll('.cat-card')).find(n=>n.textContent.includes('电视剧')).click()");
 await waitUI("快速切换后旧请求不回写",year+"?.value==='' && "+titles+".includes('测试剧')");
 assert.deepEqual(exceptions,[]);
 console.log(JSON.stringify({version:await ev("document.querySelector('.opentv-version').textContent"),checks:["all-and-unknown","observed-old-year","year-and-category-request","zero-matches-first-page","page2-strict-year","same-title-remakes","reset-and-category-switch"],externalCatalogs:false,profile:fixture}));
}finally{ws?.close();app.kill();server.closeAllConnections();server.close();}
