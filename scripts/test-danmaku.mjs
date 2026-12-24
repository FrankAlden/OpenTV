import assert from 'node:assert/strict';
import {roomId,arrange,attachComments} from './windows-danmaku.mjs';

const key=await roomId('星 河','2026','第02集',0);
assert.equal(key,'61f22dddbd8f34880d32465e41470d0ad844e2b89d4b3a738ab2fd54b8647d5d');
assert.equal(await roomId('星河','2026年','EP02',3),key);
assert.notEqual(await roomId('星河','2026','第03集',0),key);
assert.notEqual(await roomId('星河','2025','第02集',0),key);
const cue={id:1,ms:1000,message:'一起看'};
const packed=arrange(Array(300).fill(cue),960,540,()=>80);
assert(packed.length<10&&packed.length>0);
assert.equal(new Set(packed.map(p=>p.y)).size,packed.length);
assert.equal(arrange([cue,{...cue,ms:20000}],960,540,()=>80).length,2);

let calls=[],painted=[],onDestroy;
const context={clearRect(){painted=[]},measureText(){return {width:80}},strokeText(){},fillText(...args){painted.push(args)}};
class Element{
  constructor(){this.style={};this.children=[];this.clientWidth=960;this.clientHeight=540;this.value=''}
  append(item){this.children.push(item)}
  prepend(item){this.children.unshift(item)}
  addEventListener(){}
  remove(){}
  setAttribute(){}
  replaceChildren(){this.children=[]}
  getContext(){return context}
}
const store=new Map();
Object.assign(globalThis,{
 document:{createElement:()=>new Element(),createTextNode:t=>({textContent:t})},
 localStorage:{getItem:k=>store.get(k),setItem:(k,v)=>store.set(k,v),removeItem:k=>store.delete(k)},
 ResizeObserver:class {observe(){} disconnect(){}},cancelAnimationFrame(){},confirm:()=>true,
 fetch:async(url,opts)=>{
  assert(url.endsWith(key));const payload=opts.body&&JSON.parse(opts.body);calls.push(payload?.action||'read');
  return Response.json(payload?{...cue,ok:true}:{items:[cue]});
 }
});
const root=new Element(),controls=new Element(),video=Object.assign(new Element(),{paused:true,readyState:4,currentTime:3});
const art={template:{$player:root,$controlsRight:controls,$video:video},on:(name,fn)=>{if(name==='destroy')onDestroy=fn}};
const settle=()=>new Promise(done=>setImmediate(done));
attachComments(art,'星河','2026','第02集',0,async()=>key,arrange);
await settle();
const box=root.children[1],btn=text=>box.children.flatMap(row=>row.children).find(b=>b.textContent===text);
assert.equal(calls.length,0);
btn('开启弹幕').onclick();await settle();
assert.equal(painted[0][0],cue.message);
const input=box.children[2].children[0];input.value='一起看';
await btn('公开发送').onclick();await settle();
assert.deepEqual(calls,['read','send','read']);
await btn('撤回上一条').onclick();await settle();
assert.equal(calls[3],'remove');
btn('关闭弹幕').onclick();
assert.equal(painted.length,0);onDestroy();
console.log('PASS room identity, episode/year isolation, density limit, opt-in, render, send, recall, disable');
