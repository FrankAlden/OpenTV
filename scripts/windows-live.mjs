// Keep display names in sync with Catalog.channelName on Android.
export function liveName(label) {
  const satellite = /^(\w+) Satellite TV(?: (?:HD|SD|\(\d{3,4}[pi]\)|\[(?:Geo-blocked|Not 24\/7)\]))*$/i.exec(label);
  if (satellite) {
    const region = {beijing:"北京",bingtuan:"兵团",guangdong:"广东",jiangsu:"江苏",shandong:"山东",shenzhen:"深圳",
                    sichuan:"四川",yanbian:"延边",yunnan:"云南",zhejiang:"浙江",hunan:"湖南"}[satellite[1].toLowerCase()];
    if (typeof region === "string") return region+"卫视";
  }
  const m = /^CCTV[- ]?(4K|8K|[1-9]|1[0-7])(\+?)(?:\s*(?:HD|SD|高清|综合|频道|\(\d{3,4}[pi]\)|\[(?:Geo-blocked|Not 24\/7)\]))*$/i.exec(label);
  return m ? "CCTV" + m[1].toUpperCase() + m[2] : label;
}

// Use the two existing Android lists only as supplements to the enabled factory
// subscription. Do not rewrite user files or re-enable a removed subscription.
export function liveBackups(sources, enabled, lists) {
  if (!enabled || !sources.some(s => s.url === "https://live.zbds.top/tv/iptv4.txt")) return sources;
  const extra = lists.filter(s => !sources.some(existing => existing.url === s.url));
  return [...sources, ...extra.map(s => ({ ...s, supplemental: true }))];
}

export function liveRows(rows, source) {
  const result = [];
  for (const ch of rows) {
    const name = liveName(ch.name);
    const cctv = /^CCTV(?:\d{1,2}\+?|[48]K)$/.test(name);
    if (source.supplemental) {
      if (!/^https?:\/\//i.test(ch.url) || (!cctv && !/^[\u4e00-\u9fff]{2,8}卫视$/.test(name))) continue;
      if (ch.group?.includes("更新时间") || ch.name.includes("更新时间")) continue;
    }
    const group = source.supplemental ? (cctv ? "央视频道" : "卫视频道") : ch.group;
    result.push({ ...ch, name, group, source:source.name });
  }
  return result;
}

// Probe a bounded prefix only. Never forward credentials to a playlist's child
// on a different origin. Unsupported probes stay unknown so playback can try.
export async function sampleLive(url, signal, headers, request = fetch) {
  let current = new URL(url);
  let hls = false;
  const uncertain = () => ({ ok: null, hls });
  for (let step = 0; step < 3; step++) {
    const res = await request(current.href, { headers, signal, redirect: step ? "manual" : "follow" });
    const reader = res.body?.getReader();
    const buf = Buffer.alloc(65536);
    let n = 0, cap = 4096;
    try {
      if (step && res.status >= 300 && res.status < 400) return uncertain();
      if (!res.ok) return { ok: false, hls, error: "HTTP " + res.status };
      if (!reader) return { ok: false, hls, error: "响应为空" };
      while (n < cap) {
        const {done, value} = await reader.read();
        if (done) break;
        const count = Math.min(value.length, buf.length - n);
        buf.set(value.subarray(0, count), n);
        n += count;
        if (n >= 8 && buf.toString("utf8", 0, Math.min(n, 64)).trimStart().startsWith("#EXTM3U")) cap = buf.length;
      }
    } finally {
      await reader?.cancel().catch(() => {});
    }
    const text = buf.toString("utf8", 0, n).trimStart();
    if (!text.startsWith("#EXTM3U")) {
      const ts = n > 376 && buf[0] === 71 && buf[188] === 71 && buf[376] === 71;
      const mp4 = n >= 12 && /^(ftyp|styp|moof|sidx|emsg|mdat)$/.test(buf.toString("ascii",4,8));
      if (mp4 || (ts && hls)) return { ok:true, hls };
      if (ts || text.startsWith("FLV") || text.startsWith("ID3")) return uncertain();
      return { ok:false, hls, error:step ? "分片未返回媒体数据" : "未返回播放清单或视频" };
    }
    hls = true;
    if (n === cap || /#EXT-X-(KEY|BYTERANGE|GAP|PART):?/i.test(text)) return uncertain();
    const lines = text.split(/\r?\n/).map(s => s.trim()).filter(Boolean);
    const master = lines.findIndex(s => s.startsWith("#EXT-X-STREAM-INF:"));
    const targets = lines.filter(s => !s.startsWith("#"));
    const next = master >= 0 ? lines.slice(master+1).find(s => !s.startsWith("#"))
                            : targets[Math.max(0, targets.length-2)];
    if (!next || step === 2) return { ok:false, hls, error:"直播清单没有可用分片" };
    const base = new URL(res.url || current);
    current = new URL(next, base);
    if (current.origin !== base.origin || current.username || current.password ||
        !/^https?:$/.test(current.protocol)) return uncertain();
    if (master >= 0 && targets.length > 1) {
      // One bad rendition need not make an adaptive stream unavailable.
      return uncertain();
    }
  }
  return uncertain();
}

export function applyLive(changes, lists) {
  const main = "out/main/index.js", renderer = "out/renderer/assets/index-gjyGiPB_.js";
  function patch(path, from, to) {
    const src=changes.get(path);
    if(src.split(from).length!==2) throw Error("直播补丁挂载点不匹配 "+from.slice(0,60));
    changes.set(path,src.replace(from,()=>to));
  }
  const m=(from,to)=>patch(main,from,to), r=(from,to)=>patch(renderer,from,to);
  const helpers=[liveName,liveBackups,liveRows,sampleLive].map(fn=>fn.toString().replaceAll("\r\n","\n")).join("\n");
  m("function mergeChannels(raw) {",helpers+"\nfunction mergeChannels(raw) {");
  m("const sources = collectLiveSources(parsed);",
    'const presetPath = node_path.join(electron.app.getPath("userData"), "presets", "public-cms.json");\n'+
    '  const enabledPreset = list.some(s=>s.enabled && s.url===presetPath && getParsed(s.id)?.lives?.some(l=>l.url==="https://live.zbds.top/tv/iptv4.txt"));\n'+
    '  const sources = liveBackups(collectLiveSources(parsed), enabledPreset, '+JSON.stringify(lists)+');\n'+
    '  const batches = new Array(sources.length).fill([]);');
  m("sources.map(async (source) => {\n      try {\n        const text = await readSource(source, settings.timeout);",
    "sources.map(async (source, i) => {\n      try {\n        const text = await readSource(source, source.supplemental ? Math.min(5,settings.timeout) : settings.timeout);");
  m("for (const ch of channels) all.push({ ...ch, source: source.name });",
    "batches[i] = liveRows(channels,source);");
  m("stats.push({ ...source, channels: channels.length });","stats.push({ ...source, channels: batches[i].length });");
  m("const groups = mergeChannels(all);","for (const batch of batches) all.push(...batch);\n  const groups = mergeChannels(all);");
  m('const STORE = "live-health";\nconst MAX_BYTES = 4096;', 'const STORE = "live-health-v2";');
  m("return readStore(STORE, {});", "const records = await readStore(STORE, {});\n  return Object.fromEntries(Object.entries(records).filter(([,h])=>isFresh(h)));");
  const src=changes.get(main), start=src.indexOf("async function probeOne("), end=src.indexOf("async function pool(",start);
  if(start<0||end<start)throw Error("直播检测函数不匹配");
  m(src.slice(start,end),`async function probeOne(url, timeout, header) {
  const controller=new AbortController(), started=Date.now();
  const timer=setTimeout(()=>controller.abort(),timeout*1000);
  try {
    const result=await sampleLive(url,controller.signal,{"User-Agent":DEFAULT_UA,Accept:"*/*",...header});
    return {...result,ms:Date.now()-started};
  } catch(err) {
    return {ok:false,ms:Date.now()-started,error:controller.signal.aborted?"检测超时":"连接失败"};
  } finally {clearTimeout(timer);}
}
`);
  m("ok: o.ok,\n        ms: o.ms,", "ok: o.ok,\n        hls: o.hls,\n        ms: o.ms,");
  r("if (!h) unknown++;","if (h?.ok == null) unknown++;");
  r("(target) => isHttpUrl(target) ? health[target] : void 0,","(target) => isHttpUrl(target) && health[target]?.ok != null ? health[target] : void 0,");
  r("const hls = isHls(opts.url);","const hls = opts.forceHls || isHls(opts.url);");
  r("function makeM3u8Loader(referer, live) {","function makeM3u8Loader(referer, live, onDenied) {");
  r("makeM3u8Loader(opts.referer, opts.live)","makeM3u8Loader(opts.referer, opts.live, opts.onDenied)");
  r("hls.on(Hls.Events.ERROR, (_event, data) => {\n        if (!data.fatal) return;",
    "hls.on(Hls.Events.ERROR, (_event, data) => {\n"+
    "        const code = data.response?.code ?? data.networkDetails?.status;\n"+
    "        if (live && (code === 401 || code === 403 || (data.fatal && (code === 404 || code === 410)))) {\n"+
    "          hls.stopLoad();\n"+
    "          if (!onDenied?.(code)) art.notice.show = '直播源拒绝访问或已失效（HTTP ' + code + '）';\n"+
    "          return;\n"+
    "        }\n"+
    "        if (!data.fatal) return;");
  r('setResolved({ attempt, url: rawUrl, referer: "", delayMs: performance.now() - attempt.at });',
    'setResolved({ attempt, url: rawUrl, forceHls: healthRef.current[rawUrl]?.hls, referer: "", delayMs: performance.now() - attempt.at });');
  r("referer: resolvedForLine.referer || void 0,","referer: resolvedForLine.referer || void 0,\n      forceHls: resolvedForLine.forceHls,\n      onDenied: (code) => !disposed && tryNextLine(attempt, '直播源返回 HTTP ' + code),");
  r('const art = createArt(el, {\n      url,\n      referer: resolvedForLine.referer', 'let disposed = false;\n    const art = createArt(el, {\n      url,\n      referer: resolvedForLine.referer');
  r("let disposed = false;\n    const stopMonitoring = observeLivePlayback", "const stopMonitoring = observeLivePlayback");
  r('if (!tryNextLine(attempt, "这条线路拉流失败")) {',`if (!resolvedForLine.forceHls && !isHls(url) && art.video.error?.code === 4 && !/\\.(mp4|flv|webm|mpd)([?#]|$)/i.test(url)) {
        setResolved({...resolvedForLine,forceHls:true});
        return;
      }
      if (!tryNextLine(attempt, "这条线路拉流失败")) {`);
  r("if (Number.isFinite(recent?.failedAt)) {",`if (probe?.ok === false && now - probe.at < 300000) score += 10000;
    if (excluded?.size && !recent && !probe?.ok) {
      try {
        const host = new URL(line.url).hostname;
        if ([...excluded].some(i => new URL(channel.urls[i].url).hostname === host)) score += 800;
      } catch {}
    }
    if (Number.isFinite(recent?.failedAt)) {`);
  r("条线路已确认可用","条线路已读到媒体数据");
}
