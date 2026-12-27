// Offline regression suite. Run against a built portable directory, never a user's profile.
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import crypto from "node:crypto";
import {createTitleSearch,upgradeStock} from "./windows-search.mjs";

const asset=file=>JSON.parse(fs.readFileSync(new URL("../tv/app/src/main/assets/"+file,import.meta.url)));
const client=createTitleSearch(asset("search-aliases.json"));
const sites=asset("default.json").sites;
const extras=JSON.parse(fs.readFileSync(new URL("../examples/public-vod.json",import.meta.url)));
const film=(id,title,year,type,tag="HD",site="a")=>({
  vod_id:String(id),vod_name:title,vod_year:String(year),type_name:type,vod_remarks:tag,siteKey:site
});
const title="哈利·波特与魔法石";
const movie=film(1,title,2001,"剧情片");
const series=film(2,title+"(剧版)",2026,"欧美剧","更新至02集");
const second=film(9,title+"2026",2026,"欧美剧","第2集","b");
const preview=film(3,title+"预告片",2026,"预告片");
const review=film(4,title,2026,"电影解说");
const unrelated=film(5,"另一部电影",2026,"剧情片");
const list=[preview,movie,series,unrelated,review];
for (const query of ["哈利 波特","哈利波特剧场版","哈利•波特","Harry Potter","哈利·波特","哈利波特与魔法石2026"]){
  const seen=[];
  const result=await client.query(query,30,20,async (wd,time)=>{
    seen.push(wd);
    assert.ok(time>0 && time<=9);
    return wd.startsWith("哈利·波特")?list:[preview,unrelated];
  },()=>true);
  assert.equal(seen.length<=3,true);
  assert.equal(new Set(seen).size,seen.length);
  assert.deepEqual(result.map(x=>x.vod_id),["2","1","3","4"]);
}
assert.equal(client.identity(series),client.identity(second));
assert.notEqual(client.identity(series),client.identity(movie));
assert.notEqual(client.identity(series),client.identity({...movie,vod_year:"2026"}));
assert.notEqual(client.identity(movie),client.identity({...movie,vod_year:"2026"}));
assert.notEqual(client.identity(movie),client.identity({...movie,vod_year:""}));
assert.notEqual(client.identity({...movie,vod_year:""}),client.identity({...movie,vod_year:"",siteKey:"b"}));
assert.notEqual(client.identity({...movie,type_name:""}),client.identity({...movie,type_name:"",siteKey:"b"}));
assert.notEqual(client.identity(series),client.identity({...series,vod_name:title+"第二季"}));
assert.ok(client.plan("全面启动").requests.includes("盗梦空间"));
assert.ok(client.plan("蜘蛛侠崭新之日").requests.includes("蜘蛛侠：崭新之日"));
assert.equal(client.plan("蜘蛛侠：崭新之日").requests[0],"蜘蛛侠：崭新之日");
assert.ok(!client.plan("银翼杀手2049").requests.includes("银翼杀手"));
assert.ok(client.plan("阿尔法计划").requests.includes("阿尔"));
assert.deepEqual(client.plan("。。").requests,[]);
assert.deepEqual(client.plan("2012").requests,["2012"]);
assert.equal(client.plan("海上日出").rank({...movie,vod_sub:"日出 / 海上日出"}),0);
assert.ok(client.plan(title+"2001").rank(movie)<client.plan(title+"2001").rank(series));
assert.equal((await client.query("取消",30,20,()=>assert.fail(),()=>false)).length,0);
assert.equal((await client.query("哈利波特",30,20,async t=>{if(t.includes("·"))throw Error("timeout");return [movie];},()=>true)).length,1);
const typos=JSON.parse(fs.readFileSync(new URL("../tv/app/src/test/resources/search-typos.json",import.meta.url)));
for (const [query,name,term] of typos) {
  const seen=[], target=film(1,name,2026,"剧情片");
  const results=await client.query(query,30,9,async wd=>{
    seen.push(wd);
    // Test literal retrieval for hits and a noisy source for rejected rows.
    return term===null || name.includes(wd) ? [target] : [];
  },()=>true);
  assert.equal(results.length,term===null?0:1,query+" → "+name);
  assert.equal(seen[0],query);
  assert.ok(seen.length<=3 && new Set(seen).size===seen.length);
  if(term)assert.ok(seen.includes(term),query+" → "+seen);
  if(query===name)assert.equal(seen.length,1);
}
const typo="阿妈的情书", letter=film(7,"给阿嬷的情书",2026,"剧情片");
const literal=film(8,typo,2026,"剧情片");
assert.deepEqual(await client.query(typo,30,9,async()=>[letter,literal],()=>true),[literal,letter]);
assert.deepEqual(client.plan(typo).requests,[typo,"阿嬷的情书","的情书"]);
assert.deepEqual(await client.query(typo,30,9,async t=>{
  if(t==="阿嬷的情书")throw Error("timeout");
  return t==="的情书"?[letter,unrelated]:[];
},()=>true),[letter]);
assert.ok(!createTitleSearch([["春风夜雨"],["春风细雨"]]).plan("春风喜雨").requests.includes("春风夜雨"));
let active=true;
assert.deepEqual(await client.query(typo,30,9,async()=>{active=false;return [letter];},()=>active),[]);
assert.equal(sites.length,8);
assert.equal(new Set([...sites,...extras.sites].map(s=>s.api)).size,sites.length+extras.sites.length);
assert.ok([...sites,...extras.sites].every(s=>s.api.startsWith("https://")&&!/wujinapi|qlys|zuidapi/.test(s.api)));

const archive=fs.readFileSync(path.join(process.argv[2],"resources","app.asar"));
const tree=JSON.parse(archive.toString("utf8",16,16+archive.readUInt32LE(12)));
function entry(name){
  const rec=name.split("/").reduce((node,key)=>node.files[key],tree);
  const start=8+archive.readUInt32LE(4)+Number(rec.offset);
  return archive.toString("utf8",start,start+rec.size);
}
function region(src,a,b){
  const start=src.indexOf(a),end=src.indexOf(b,start);
  assert.ok(start>=0&&end>start,a);
  return src.slice(start,end);
}
const main=entry("out/main/index.js"), ui=entry("out/renderer/assets/index-gjyGiPB_.js");
new vm.Script(main);
new vm.Script(ui);
const raw=vm.runInNewContext(region(main,"const PUBLIC_CMS =","const SOURCE_PRESETS")+"PUBLIC_CMS.config");
assert.deepEqual(JSON.parse(JSON.stringify(raw.sites)),sites);
assert.equal(raw.lives.length,1);
assert.ok(raw.tvboxDesktop.home.sections.every(x=>sites.some(s=>s.key===x.site)));
assert.equal(raw.tvboxDesktop.home.sections.at(-1).typeId,46);
const digest=obj=>crypto.createHash("sha256").update(JSON.stringify(obj)).digest("hex");
const source={kind:"file",enabled:true,url:"data/presets/public-cms.json"};
const stock={...raw,note:"edited",sites:raw.sites.slice(0,5)};
assert.equal(upgradeStock(stock,source,raw,extras,digest),stock);
const oldDigest=()=>"e69042438dbcd7e903ac724106d07e7df30d441fea10d74f611e02f1898529c7";
assert.equal(upgradeStock(stock,source,raw,extras,oldDigest),raw);
for(const patch of [{enabled:false},{kind:"url"},{url:"other.json"}])
  assert.equal(upgradeStock(stock,{...source,...patch},raw,extras,oldDigest),stock);

// Optional second path points at the prior portable build. Read only the two shipped presets.
if (process.argv[3]) {
  const previous=fs.readFileSync(path.join(process.argv[3],"resources","app.asar"));
  const header=JSON.parse(previous.toString("utf8",16,16+previous.readUInt32LE(12)));
  const item=header.files.out.files.main.files["index.js"];
  const start=8+previous.readUInt32LE(4)+Number(item.offset);
  const prevMain=previous.toString("utf8",start,start+item.size);
  const legacy=vm.runInNewContext(region(prevMain,"const PUBLIC_CMS =","const SOURCE_PRESETS")+"PUBLIC_CMS.config");
  const oldExtras=JSON.parse(fs.readFileSync(path.join(process.argv[3],"public-vod.json")));
  const saved=[
    {...source,id:"default",raw:legacy},
    {...source,id:"extra",url:"data/opentv-public-vod.json",raw:oldExtras},
    {...source,id:"custom",url:"data/own/public-cms.json",raw:{...legacy,sites:[{...legacy.sites[0],key:"own"},...legacy.sites.slice(1)]}}
  ];
  const before=JSON.stringify(saved);
  const store=vm.runInNewContext(region(main,"const PUBLIC_CMS =","const SOURCE_PRESETS")+
    region(main,"const STRING_TYPE_MAP =","async function getSite(key)")+"\n({hydrate,getSites,loadConfigSource})",{
      node_crypto:crypto,readStore:async key=>key==="sources"?saved:{ffzy:{enabled:false}},
      node_fs:{promises:{readFile:async name=>JSON.stringify(saved.find(s=>s.url===name).raw)}}
    });
  await store.hydrate();
  const all=await store.getSites();
  assert.equal(all.length,sites.length+extras.sites.length+2);
  assert.equal(all.find(s=>s.key==="subo").sourceId,"custom");
  assert.ok(all.every(s=>s.searchable && (s.type===3||s.type===4)));
  assert.equal(all.find(s=>s.key==="ffzy").enabled,false);
  assert.equal(all.find(s=>s.key==="own").api,legacy.sites[0].api);
  for(const [i,n] of [8,3,5].entries()) assert.equal((await store.loadConfigSource(saved[i])).sites.length,n);
  assert.equal(JSON.stringify(saved),before);
  console.log("PASS Previous Windows portable presets, disabled site, custom configuration, reload and sync.");
}

// Exercise the emitted search worker, then grouping, source switching and pagination.
const calls=[];
const program=region(main,"const openTvTitles=","function parseLines(");
const api=vm.runInNewContext(program+"\n({searchAll,cancelSearch})",{
  getSites:async()=>sites.map(s=>({...s,type:3,enabled:true,searchable:true})),
  getSettings:async()=>({timeout:20,concurrency:4}),resolveHeader:async()=>({}),
  buildCmsUrl:(site,q)=>q.wd,fetchText:async word=>{calls.push(word);return word;},
  parseLooseJson:word=>({list:word==="哈利·波特"?list:word==="阿嬷的情书"?[letter,unrelated]:[unrelated]}),absolutize:s=>s,
  isCmsOk:()=>true,asArray:s=>s
});
const found=await api.searchAll("哈利波特剧场版");
assert.equal(found.total,8);
assert.equal(found.results.length,8);
assert.ok(found.results.every(r=>r.ok&&r.list.length===4&&r.list[0].vod_id==="2"));
assert.equal(calls.length,16);
const render=vm.runInNewContext(region(ui,"const COMMENTARY_RE =","const libraryKey =")+
    region(ui,"const openTvTitles=","let toastSeq =")+"\n({mergeResults,findSourceGroup})");
calls.length=0;
const recovered=await api.searchAll(typo);
assert.equal(calls.length,16);
const posters=render.mergeResults(recovered.results,{keyword:typo}).merged;
assert.equal(posters.length,1);
assert.equal(posters[0].vod_name,letter.vod_name);
assert.equal(posters[0].allSiteKeys.length,8);
console.log("PASS",typos.length,"shared typo cases, fallback, priority and packaged multi-site retrieval.");
const data=[{list:[movie,series,review,preview]},{list:[second]}];
const merged=render.mergeResults(data,{keyword:"哈利波特剧场版"});
assert.equal(merged.hidden,1);
assert.equal(merged.merged.length,3);
assert.equal(merged.merged[0].allSiteKeys.length,2);
assert.equal(merged.merged[0].vod_year,"2026");
assert.equal(merged.merged[1].vod_year,"2001");
const byMovie=render.findSourceGroup(data,{...movie,vodName:title,vodId:"1"},new Map());
assert.deepEqual(Array.from(byMovie,x=>x.vod_id),["1"]);
const byTv=render.findSourceGroup(data,{...second,vodName:second.vod_name,vodId:"9"},new Map());
assert.deepEqual(Array.from(byTv,x=>x.vod_id),["9","2"]);
const ordered=render.mergeResults(data,{previousOrder:new Map([[client.identity(movie),0]])});
assert.equal(ordered.merged[0].vod_year,"2001");
// Run the same cases as Android against the actual packaged renderer and detail picker.
const fixtures=JSON.parse(fs.readFileSync(new URL("../tv/app/src/test/resources/search-groups.json",import.meta.url)));
const batches=fixtures.map(([,name,year,type,tag],i)=>({list:[film(i,name,year,type,tag,"site-"+i)]}));
const options={keyword:"测试",filterCommentary:false};
const expected=new Map();
for (const [i,[group]] of fixtures.entries()) {
  if(!expected.has(group)) expected.set(group,[]);
  expected.get(group).push(String(i));
}
const ids=rows=>Array.from(rows,v=>String(v.vod_id)).sort();
for(const input of [batches,[...batches].reverse()]) {
  const cards=render.mergeResults(input,options).merged;
  assert.equal(cards.length,expected.size);
  for(const card of cards) {
    const group=fixtures[card.vod_id][0], want=expected.get(group).sort();
    assert.deepEqual(ids([card,...card.alternatives]),want,group);
    assert.equal(card.allSiteKeys.length,want.length);
    for(const item of [card,...card.alternatives]) {
      const current={siteKey:item.siteKey,vodId:Number(item.vod_id),vodName:"详情页异名"};
      const sources=render.findSourceGroup(input,current,new Map(),false);
      assert.deepEqual(ids(sources),want,group);
      assert.equal(sources[0].vod_id,item.vod_id);
    }
  }
}
const remake=[film(1,"归途",2000,"剧情片"),film(2,"归途","","剧情片","HD","b"),film(3,"归途",2020,"剧情片","HD","c")];
assert.equal(render.mergeResults([{list:remake.slice(0,2)}],options).merged.length,1);
assert.equal(render.mergeResults([{list:remake}],options).merged.length,3);
assert.equal(render.mergeResults([{list:remake.slice(0,2)}],{}).merged.length,2);
const duplicate={...remake[0],vod_id:"4",vod_remarks:"TC"};
const sameSite=render.mergeResults([{list:[duplicate,...remake.slice(0,2)]}],options).merged;
assert.equal(sameSite.length,1);
assert.deepEqual(ids([sameSite[0],...sameSite[0].alternatives]),["1","2"]);
const missing=render.findSourceGroup([{list:remake.slice(0,1)}],{siteKey:"else",vodName:"归途",vodId:"5",type_name:"剧情片"},new Map());
assert.deepEqual(Array.from(missing,v=>v.vod_id),["5","1"]);
console.log("PASS",fixtures.length,"shared rows,",expected.size,"groups, reverse arrival, delayed remakes, duplicates and source lists.");
console.log("PASS Windows packaged search, grouping, year, type, aliases, source selection, 8 defaults, stock migration and custom source protection.");
