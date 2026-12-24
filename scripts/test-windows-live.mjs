import assert from "node:assert/strict";
import {liveName,liveRows,liveBackups,sampleLive} from "./windows-live.mjs";

const standard={name:"IPv4",url:"https://live.zbds.top/tv/iptv4.txt"};
const extra={name:"IPTV-org",url:"https://tv.example/test"};
assert.deepEqual(liveBackups([standard],false,[extra]),[standard]);
assert.deepEqual(liveBackups([extra],true,[standard]),[extra]);
assert.equal(liveBackups([standard,extra],true,[extra]).length,2);
const sources=liveBackups([standard],true,[extra]);
assert.equal(sources[1].supplemental,true);
assert.equal(liveName("CCTV-17 HD (1080p)"),"CCTV17");
assert.equal(liveName("CCTV-5+ (1080p)"),"CCTV5+");
assert.equal(liveName("CCTV-4K HD (1080p)"),"CCTV4K");
assert.equal(liveName("CCTV-4 欧洲"),"CCTV-4 欧洲");
assert.equal(liveName("Beijing Satellite TV [Not 24/7]"),"北京卫视");
assert.equal(liveName("CCTV+ 1 (600p)"),"CCTV+ 1 (600p)");
const rows=["CCTV-17 HD (1080p)","Other","浙江卫视","CCTV5"].map((name,i)=>({name,url:i===3?"file:///a":"https://tv.example/"+i}));
assert.deepEqual(liveRows(rows,sources[1]).map(ch=>ch.name),["CCTV17","浙江卫视"]);
assert.equal(liveRows(rows,standard).length,4);

const media="#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4,\na.ts\n#EXTINF:4,\nb.ts\n";
const master="#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=7200000\nhd/list.m3u8\n";
const ts=Buffer.alloc(564);
ts[0]=ts[188]=ts[376]=71;
async function test(data,ok,expected,hls=true){
  const calls=[];
  const result=await sampleLive("https://tv.example/channel",new AbortController().signal,{},async url=>{
    const entry=data[calls.length]; calls.push(new URL(url).pathname);
    if(entry===undefined)throw Error("unexpected request");
    return typeof entry==="number"?new Response(null,{status:entry}):new Response(entry);
  });
  assert.deepEqual(calls,expected);
  assert.equal(result.ok,ok);
  assert.equal(result.hls,hls);
}
await test([master,media,ts],true,["/channel","/hd/list.m3u8","/hd/a.ts"]);
await test([media,403],false,["/channel","/a.ts"]);
await test([media,"<html>offline</html>"],false,["/channel","/a.ts"]);
await test([media.replace("a.ts","https://other.example/a.ts")],null,["/channel"]);
await test([media.replace("a.ts","file:///a.ts")],null,["/channel"]);
await test(["#EXTM3U\n#EXT-X-KEY:METHOD=AES-128\n"+media],null,["/channel"]);
await test(["#EXTM3U\n"],false,["/channel"]);
await test(["<html>error</html>"],false,["/channel"],false);
await test([Buffer.from("0000ftypisom")],true,["/channel"],false);
await test([media,302],null,["/channel","/a.ts"]);
console.log("PASS Windows live channel aliases, source preferences and 10 offline media checks.");
