// This function is embedded in both isolated Electron contexts at build time.
// Keep the search examples in sync with the Android VodSearch fixtures.
export function createTitleSearch(groups) {
  const clean = s => String(s ?? "").normalize("NFKC").trim();
  const key = s => clean(s).replace(/[\p{P}\s\p{Z}·•・‧⋅]+/gu,"").toLowerCase();
  const edition = /(?:剧场版|电视剧版?|剧版|电影版?|新版|完整版|高清版?|预告片?|解说)$/;
  const aliases = new Map();
  for (const group of groups) for (const name of group) aliases.set(key(name),group[0]);
  function expand(s) {
    let longest = "";
    for (const name of aliases.keys()) if (name.length > longest.length && s.startsWith(name)) longest=name;
    return longest ? aliases.get(longest)+s.slice(longest.length) : "";
  }
  // Only a single Han substitution is recoverable. Numbers, parts and seasons
  // are significant. A near match is never used as a grouping key.
  const han=/[\u3400-\u9fff]/;
  const part=/[零〇一二三四五六七八九十百千万两上下中前后终季集部篇章]/;
  function oneTypo(a,b) {
    if (a.length!==b.length) return false;
    let changed=false;
    for (let i=0;i<a.length;i++) {
      if (a[i]===b[i]) continue;
      if (changed || !han.test(a[i]) || !han.test(b[i]) || part.test(a[i]) || part.test(b[i])) return false;
      changed=true;
    }
    return changed;
  }
  function correction(stem) {
    let candidate="";
    for (const name of aliases.keys()) {
      if (!oneTypo(stem,name)) continue;
      if (candidate && aliases.get(candidate)!==aliases.get(name)) return "";
      candidate=name;
    }
    return candidate;
  }
  function kind(s) {
    if (/纪录片|记录片/.test(s)) return "纪录片";
    if (s.includes("短剧")) return "短剧";
    if (/剧版|电视剧|连续剧|剧集|欧美剧|日本?剧|韩国?剧|日韩剧|国产剧|港台剧|美剧|海外剧|台湾?剧|香港剧|港剧|英剧|内地剧|大陆剧|泰国?剧|更新至.*集|第\d+集/.test(s)) return "剧集";
    if (/电影|剧情片|喜剧片|科幻片|动作片|恐怖片|爱情片|奇幻片|动画片|战争片|悬疑片|犯罪片|冒险片|惊悚片|武侠片|灾难片|家庭片|历史片|传记片|古装片/.test(s)) return "电影";
    if (/动漫|动画|番剧/.test(s)) return "动漫";
    if (/综艺/.test(s)) return "综艺";
    return "";
  }
  function quality(s, tag="") {
    if (/解说|速看|盘点|混剪|拆解|影评|剧情介绍|一口气看完|分钟看完/.test(s)) return 3;
    if (/预告|先导片|花絮|片花|特辑|trailer|teaser/i.test(s)) return 2;
    if (/抢先版|枪版|^(?:TC|TS|CAM)(?:\b|中字|国语|版)/i.test(tag)) return 1;
    return 0;
  }
  function metadata(v) {
    const year=clean(v.vod_year).match(/^((?:18|19|20)\d{2})(?:年|(?:[-/.]\d{1,2}){1,2})?$/)?.[1] ||
      clean(v.vod_name).match(/.[(\[【]\s*((?:18|19|20)\d{2})年?\s*[)\]】]$/)?.[1] || "";
    const text=[v.type_name,v.vod_name,v.vod_remarks].filter(Boolean).join(" ");
    const category=clean(v.type_name);
    let type=kind(category);
    if (type==="动漫" || category==="动画片") {
      if (/\d+\s*集|连载|第[一二三四五六七八九十\d]+季/.test(text)) type="动漫";
      else if (/^(?:更新至)?(?:正片|高清|超清|蓝光|HD|BD|4K|1080P|2160P)/i.test(v.vod_remarks) || v.vod_name?.includes("剧场版")) type="电影";
    }
    if (!type) {
      if (v.vod_name?.includes("剧版")) type="剧集";
      else if (v.vod_name?.includes("电影版")) type="电影";
      else type=kind(v.vod_remarks || "") || (/^(?:未知|其他|其它|未分类|暂无|其他片|综合|null|0|-)$/i.test(category)?"":category);
    }
    const q=quality(text,v.vod_remarks);
    return {year,type,q};
  }
  function label(v) {
    let {year,type,q}=metadata(v);
    for (const other of v.alternatives || []) {
      if (year && type) break;
      const info=metadata(other);
      year ||= info.year;
      type ||= info.type;
    }
    return [year,q===3?"解说":q===2?"预告":type,v.vod_remarks].filter(Boolean).join(" · ");
  }
  function identity(v) {
    const {year,type,q}=metadata(v);
    // Browse pagination needs a stable key independent of other pages.
    if (!year || !type) return JSON.stringify(["id",v.siteKey,String(v.vod_id ?? v.vodId)]);
    let name=key(v.vod_name).replace(/(?:高清版?|超清|蓝光|完整版?|全集|全\d+集|国语版?|粤语版?|普通话版?|中字|双语|hd|bd|4k|1080p|720p|2160p)$/i,"");
    if (year && name.length>4 && name.endsWith(year)) name=name.slice(0,-4);
    if (type==="剧集") name=name.replace(/(?:电视剧版|剧版)$/,"");
    if (type==="电影") name=name.replace(/电影版$/,"");
    return name ? JSON.stringify([name,year,type,q>=2?q:0]) : "";
  }
  const cut=/(?:高清版?|超清版?|蓝光版?|完整版|全集|全\d+集|国粤双语版?|国粤语版?|国语版?|粤语版?|普通话版?|中文版|英语版|日语版|原声版|原版配音|国配|中英双字|中文字幕|中字|双语版?|hd|bd|4k版?|1080p|720p|2160p)$/;
  function season(name) {
    const match=name.match(/第([一二三四五六七八九十]{1,3}|\d{1,2})季$|s(\d{1,2})$/);
    if (!match?.index || (match[2] && /[a-z]/.test(name[match.index-1]))) return name;
    const n=match[1] || match[2], digits="零一二三四五六七八九";
    let number=Number(n);
    if (!Number.isFinite(number)) {
      const tens=n.indexOf("十");
      if ((tens<0 && n.length!==1) || tens>1 || n.length>tens+2) return name;
      const hi=tens<0?0:tens===0?1:digits.indexOf(n[0]);
      number=hi*10+(n.endsWith("十")?0:digits.indexOf(n.at(-1)));
    }
    return name.slice(0,match.index)+"第"+number+"季";
  }
  function titleKey(v,{type,year,q}) {
    let name=key(v.vod_name);
    for (let i=0;i<6 && name;i++) {
      let shorter=name.replace(cut,"");
      if (year && shorter.endsWith(year+"年")) shorter=shorter.slice(0,-1);
      if (year && shorter.length>4 && shorter.endsWith(year)) {
        shorter=shorter.slice(0,-4);
        year="";
      }
      if (type==="剧集") shorter=shorter.replace(/(?:电视剧版|剧版)$/,"");
      if (type==="电影") shorter=shorter.replace(/电影版$/,"");
      if (!shorter || shorter===name) break;
      name=shorter;
    }
    if (!name) return JSON.stringify(["id",v.siteKey,String(v.vod_id ?? v.vodId)]);
    name=season(name);
    const number=name.match(/\d+$/)?.[0];
    const base=number && aliases.get(name.slice(0,-number.length));
    if (aliases.has(name)) name=key(aliases.get(name));
    else if (base) name=key(base)+number;
    return JSON.stringify([name,q>=2?q:0]);
  }
  // Resolve absent fields only from unambiguous evidence for this title, using
  // the original rows so a missing year cannot join two different remakes.
  function groupKeys(items) {
    const titles=new Map(), rows=new Map();
    function record(values,field,value) {
      if (value) values.set(field,values.has(field) && values.get(field)!==value ? "" : value);
    }
    for (const v of items) {
      const info=metadata(v), title=titleKey(v,info), {year,type}=info;
      if (!titles.has(title)) titles.set(title,{years:new Map(),types:new Map()});
      const {years,types}=titles.get(title);
      record(years,"",year);
      record(types,"",type);
      if (type) record(years,type,year);
      if (year) record(types,year,type);
      rows.set(v,{title,year,type});
    }
    for (const [v,{title,year,type}] of rows) {
      const {years,types}=titles.get(title);
      rows.set(v,JSON.stringify([title,year || (years.get(type) ?? years.get("") ?? ""),
        type || (types.get(year) ?? types.get("") ?? "")]));
    }
    return rows;
  }
  const corrected=3, near=4;
  function plan(input) {
    const raw=String(input??"").trim(), simple=key(raw);
    const matchYear=simple.replace(edition,"").match(/^(.+?)((?:19|20)\d{2})年?$/);
    const suffix=matchYear && Number(matchYear[2])<=new Date().getFullYear()+1 ? matchYear : null;
    const year=suffix?.[2] || "";
    const stem=(suffix?.[1]||simple).replace(edition,"")||simple;
    const canonical=expand(stem);
    const needles=new Set([simple,stem,key(canonical)].filter(Boolean));
    const rewrite=Boolean(canonical&&canonical!==raw);
    const fuzzy=/^[\u3400-\u9fff0-9]{4,32}$/.test(stem) && stem.replace(/\d/g,"").length>=4;
    const guess=fuzzy && !canonical ? correction(stem) : "";
    const full=guess ? aliases.get(guess) : "", fullKey=key(full);
    // Short aliases may be the only substring indexed by a site. Prefer the
    // original spelling first, then try the closest known title if unambiguous.
    const variants=new Set([raw,canonical]);
    if (guess) variants.add(guess===fullKey ? full : guess);
    else variants.add(stem);
    const prefix=key(canonical)||stem;
    if (/^[\u3400-\u9fff].{2,}/u.test(prefix)) {
      const n=prefix.length>=6?3:2;
      // Disjoint ends leave at least one intact search term after a typo.
      // They retrieve candidates only, never qualify a result on their own.
      if (!guess) variants.add(Array.from(prefix).slice(0,n).join(""));
      if (fuzzy) variants.add(stem.slice(-Math.min(3,stem.length-n)));
    }
    else if(raw.indexOf(" ")>=3) variants.add(raw.split(" ")[0]);
    const requests=needles.size ? [...variants].filter(Boolean).slice(0,3) : [];
    const format=kind(raw), desired=quality(raw);
    function match(title) {
      let score=Infinity;
      for (const n of needles) {
        if(title===n)return 0;
        if(title.startsWith(n))score=1;
        else if(title.includes(n))score=Math.min(2,score);
      }
      if (score!==Infinity) return score;
      if (guess && (title.startsWith(fullKey) || aliases.get(title)===full)) return corrected;
      if (fuzzy && oneTypo(stem,title)) return near;
      return Infinity;
    }
    function rank(v) {
      const info=metadata(v), title=key(v.vod_name);
      let m=Math.min(match(title),match(title.replace(edition,"")));
      if (info.year && title.endsWith(info.year)) m=Math.min(m,match(title.slice(0,-4)));
      if(m>0 && v.vod_sub)for(const a of v.vod_sub.split(/[/|,，、;；]+/,20)) m=Math.min(m,match(key(a)));
      if (fuzzy && !Number.isFinite(m)) m=match(title.replace(cut,""));
      if (!Number.isFinite(m))return Infinity;
      const q=desired>=2 ? (info.q===desired?0:4) : info.q;
      const hint=(year&&year!==info.year?2:0)+(format&&format!==info.type?1:0);
      return q*100+hint*10+m;
    }
    return {requests,rank,rewrite};
  }
  async function query(word,limit,timeout,request,current) {
    const p=plan(word), hits=new Map(), start=Date.now();
    for (const [index,term] of p.requests.entries()) {
      if(!current())break;
      const budget=Math.min(timeout,9)-(Date.now()-start)/1000;
      if(budget<0.5 && index>0)break;
      let batch;
      try { batch=await request(term,index===0?Math.min(timeout,9):Math.min(budget,3.2)); }
      catch (e) { if(index===0)throw e;continue; }
      if(!current())return [];
      for(const item of batch) {
        const score=p.rank(item);
        if(Number.isFinite(score)) hits.set(item.vod_id,{item,score});
      }
      if((index!==0||!p.rewrite) && [...hits.values()].some(x=>x.score<=1||x.score===corrected))break;
    }
    return [...hits.values()].sort((a,b)=>a.score-b.score || metadata(b.item).year.localeCompare(metadata(a.item).year))
      .slice(0,limit).map(h=>h.item);
  }
  return {plan,query,identity,groupKeys,metadata,label};
}

// Only project known, unmodified bundled files onto the current presets. A custom URL,
// edited JSON, disabled source or removed subscription must stay under the user's control.
export function upgradeStock(raw,source,current,extras,digest) {
  if(!raw || source.kind!=="file" || !source.enabled) return raw;
  const file=source.url.split(/[\\/]/).pop();
  if(file==="public-cms.json" && raw.sites?.length===5 &&
      digest(raw)==="e69042438dbcd7e903ac724106d07e7df30d441fea10d74f611e02f1898529c7") return current;
  if(file==="opentv-public-vod.json" && raw.sites?.length===14 &&
      digest(raw)==="562c091185c1ea8888a88ed92cb42b996bd1aafd6c8176ccf72ee272a80aeac2") return extras;
  return raw;
}

export function applySearch(changes,{sites,aliases,extras}) {
  const main="out/main/index.js", renderer="out/renderer/assets/index-gjyGiPB_.js";
  function edit(path,from,to,count=1){
    const source=changes.get(path), parts=source.split(from);
    if(parts.length!==count+1)throw Error("Search patch expected "+count+" matches: "+from.slice(0,90));
    changes.set(path,parts.join(to));
  }
  function region(path,left,right,body){
    const src=changes.get(path),start=src.indexOf(left),end=src.indexOf(right,start);
    if(start<0||end<=start)throw Error("Search region mismatch "+left);
    edit(path,src.slice(start,end),body);
  }
  const m=(...args)=>edit(main,...args), r=(...args)=>edit(renderer,...args);
  const embed=fn=>fn.toString().replaceAll("\r\n","\n");
  const helper='const openTvTitles=('+embed(createTitleSearch)+')('+JSON.stringify(aliases)+');\n';
  m('const DEFAULT_LIMIT = 30;',helper+'const DEFAULT_LIMIT = 30;');
  m('    vod_name: s(raw.vod_name ?? raw.name),',
    '    vod_name: s(raw.vod_name ?? raw.name),\n    vod_sub: [raw.vod_sub,raw.vod_alias,raw.vod_en].filter(Boolean).join("|").slice(0,512),');
  m('async function searchSite(site, wd, limit = DEFAULT_LIMIT) {',
    'async function searchSite(site, wd, limit = DEFAULT_LIMIT, token=currentToken) {');
  m('list = await searchCms(site, wd, limit, timeout);',
    'list = await openTvTitles.query(wd,limit,timeout,(term,budget)=>searchCms(site,term,Math.max(80,limit),budget),()=>token===currentToken);');
  m('list = await searchHtml(site, wd, limit, timeout);',
    'list = await openTvTitles.query(wd,limit,timeout,(term,budget)=>searchHtml(site,term,limit,budget),()=>token===currentToken);');
  m('const result = await searchSite(targets[index], keyword, limit);',
    'const result = await searchSite(targets[index], keyword, limit, token);');

  // Use the Android CMS manifest, with the existing desktop home layout and live feed.
  region(main,'  desc: "实测存活的 5 个公开采集接口','    // 只留 IPv4',[
    '  desc: "按片名、别名搜索影视，包含直播频道列表。",',
    '  siteCount: '+sites.length+', liveCount: 1,',
    '  config: {',
    '    format: "tvbox-desktop/1", name: "公开可用源（苹果CMS 采集站）",',
    '    sites: '+JSON.stringify(sites)+',',''
  ].join('\n'));
  m('site: "subo"','site: "opentv_bfzy", typeId: 46');
  m('async function listSources() {',[
    embed(upgradeStock),
    'function openTvStock(raw,source){',
    '  return upgradeStock(raw,source,PUBLIC_CMS.config,'+JSON.stringify(extras)+',',
    '    obj=>node_crypto.createHash("sha256").update(JSON.stringify(obj)).digest("hex"));',
    '}',
    'async function listSources() {'
  ].join('\n'));
  m('  const list = await readStore(NAME$1, []);\n  return Array.isArray(list) ? list : [];',[
    '  const list = await readStore(NAME$1, []);',
    '  return Array.isArray(list) ? list.map(source=>{',
    '    const raw=openTvStock(source.raw,source);',
    '    return raw===source.raw ? source : {...source,raw,siteCount:raw.sites.length};',
    '  }) : [];'
  ].join('\n'));
  m('return parseConfig(json, { sourceId: source.id,','return parseConfig(openTvStock(json,source), { sourceId: source.id,');

  // Resolve a search using the entire currently visible batch. Keep the browse key
  // independent of the loaded pages so pagination cannot move existing cards.
  region(renderer,'function matchRank(name, keyword) {','function collapseBySite(list) {',helper);
  r('  const { keyword = "", filterCommentary = true } = options;',[
    '  const { keyword = "", filterCommentary = true } = options;',
    '  const keys=keyword ? openTvTitles.groupKeys(searchRows(results,filterCommentary)) : null;'
  ].join('\n'));
  r('const key = normalizeName(name);','const key = keys ? keys.get(vod) : openTvTitles.identity(vod);');
  r('const k = normalizeName(v.vod_name);','const k = openTvTitles.identity(v);',2);
  r('previous.get(normalizeName(a2.vod_name))','previous.get(openTvTitles.identity(a2))');
  r('previous.get(normalizeName(b2.vod_name))','previous.get(openTvTitles.identity(b2))');
  r('    const sa = scoreCandidate(a2);\n    const sb = scoreCandidate(b2);\n    if (sa !== sb) return sb - sa;\n    return (a2.vod_name',[
    '    const qa=openTvTitles.metadata(a2).q, qb=openTvTitles.metadata(b2).q;',
    '    if(qa!==qb)return qa-qb;',
    '    const sa = scoreCandidate(a2);',
    '    const sb = scoreCandidate(b2);',
    '    if (sa !== sb) return sb - sa;',
    '    return (a2.vod_name'
  ].join('\n'));
  region(renderer,'  merged.sort((a2, b2) => {\n    const ra = matchRank','    if (a2.allSiteKeys.length',[
    '  const order=new Map();',
    '  if(keyword){',
    '    const plan=openTvTitles.plan(keyword);',
    '    for(const v of merged)order.set(v,{score:Math.min(plan.rank(v),...v.alternatives.map(plan.rank)),year:openTvTitles.metadata(v).year});',
    '  }',
    '  merged.sort((a2,b2)=>{',
    '    if(keyword){',
    '      const a=order.get(a2),b=order.get(b2);',
    '      if(a.score!==b.score)return a.score-b.score;',
    '      if(a.year!==b.year)return b.year.localeCompare(a.year);',
    '    }',''
  ].join('\n'));
  region(renderer,'  const target = normalizeName(current.vodName);','    out.unshift({\n      vod_id: current.vodId,',[
    '  const rows=searchRows(results,filterCommentary);',
    '  const selected=rows.find(v=>v.siteKey===current.siteKey && String(v.vod_id)===String(current.vodId));',
    '  const anchor=selected || {...current,vod_name:current.vodName};',
    '  const keys=openTvTitles.groupKeys(selected ? rows : [...rows,anchor]);',
    '  const target=keys.get(anchor);',
    '  const others=rows.filter(v=>v.siteKey!==current.siteKey && keys.get(v)===target);',
    '  const out=collapseBySite(others);',
    '  if(selected)out.unshift(selected);',
    '  else {',''
  ].join('\n'));
  r('function collapseBySite(list) {',[
    'function searchRows(results,filterCommentary){',
    '  return results.flatMap(r=>r.list).filter(v=>v.vod_name?.trim() &&',
    '    !(filterCommentary && isCommentary(v.vod_name,v.type_name)));',
    '}',
    'function collapseBySite(list) {'
  ].join('\n'));
  r('{ siteKey, vodId, vodName: detail.vod_name }','{ ...detail, siteKey, vodId, vodName: detail.vod_name }',2);
  r('const altCount = vod.allSiteKeys?.length ?? 1;','const altCount = vod.allSiteKeys?.length ?? 1;\n  const caption = vod.allSiteKeys ? openTvTitles.label(vod) : vod.vod_remarks;');
  r('vod.vod_remarks ? /* @__PURE__ */ jsxRuntimeExports.jsx("span", { className: "vod-card-remarks", children: vod.vod_remarks })',
    'caption ? jsxRuntimeExports.jsx("span", { className: "vod-card-remarks", title:caption, children:caption })');
  r('const visible = !isBrowsing && siteFilter ? merged.filter((v) => v.allSiteKeys.includes(siteFilter)) : merged;',[
    'const visible = !isBrowsing && siteFilter ? merged.filter(v=>v.allSiteKeys.includes(siteFilter)).map(v=>{',
    '    if(v.siteKey===siteFilter)return v;',
    '    const entries=[v,...v.alternatives];',
    '    return {...entries.find(a=>a.siteKey===siteFilter),allSiteKeys:v.allSiteKeys,alternatives:entries.filter(a=>a.siteKey!==siteFilter)};',
    '  }) : merged;'
  ].join('\n'));
}
