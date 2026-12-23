// Add only year-aware catalog behavior to the hash-pinned desktop base.
export const baseVersion = "0.1.1";
export function releaseYear(value) {
  const s = String(value ?? "").trim();
  const m = /^(\d{4})(?:年|(?:[-/.]\d{1,2}){1,2})?$/.exec(s);
  return m && +m[1] >= 1888 && +m[1] <= 2099 ? m[1] : "";
}
export function yearChoices(observed, selected, current) {
  const choices = new Set([...observed, selected].map(releaseYear).filter(Boolean));
  for(let y=current;y>=1990;y--) choices.add(String(y));
  return [...choices].sort((a,b)=>b-a);
}
export function applyYearFilter(changes, baseline, version) {
 const main="out/main/index.js", preload="out/preload/index.js", renderer="out/renderer/assets/index-gjyGiPB_.js";
 changes.set(preload,baseline.data(preload).toString("utf8"));
 function patch(file,pairs) {
   let t=changes.get(file);
   for(const [a,b] of pairs){
     if(t.indexOf(a)<0||t.indexOf(a)!==t.lastIndexOf(a)) throw Error("Desktop year overlay: expected unique "+a.slice(0,100));
     t=t.replace(a,()=>b);
   }
   changes.set(file,t);
 }
 patch(preload,[['(bucket, sub = "", page = 1) => electron.ipcRenderer.invoke(IPC.categoryBrowse, bucket, sub, page)','(bucket, sub = "", page = 1, year = "") => electron.ipcRenderer.invoke(IPC.categoryBrowse, bucket, sub, page, year)']]);
 patch(main,[
  ['function buildCmsBrowseUrl(site, ac, types, pg) {', releaseYear.toString()+'\nfunction buildCmsBrowseUrl(site, ac, types, pg, year = "") {'],
  ['return buildCmsUrl(site, { ac, t: types[0] ?? "", pg });','const base = buildCmsUrl(site, { ac, t: types[0] ?? "", pg });\n    if (!year) return base;\n    const u=new URL(base); u.searchParams.set("year",year); return u.href;'],
  ['params.set("pg", String(pg));','params.set("pg", String(pg)); if(year) params.set("year",year);'],
  ['async function browseSite(site, typeIds, page, limit)','async function browseSite(site, typeIds, page, limit, year)'],
  ['buildCmsBrowseUrl(site, "detail", typeIds, page)','buildCmsBrowseUrl(site, "detail", typeIds, page, year)'],
  ['const list = raw.slice(0, limit).map((item) => cmsItemToVod(item, site));','const mapped=(year ? raw : raw.slice(0,limit)).map(item=>cmsItemToVod(item,site));\n    const knownYears=[...new Set(mapped.map(v=>releaseYear(v.vod_year)).filter(Boolean))];\n    const list=year ? mapped.filter(v=>releaseYear(v.vod_year)===year).slice(0,limit) : mapped;'],
  ['? reported : list.length ? page + 1 : page;', '? reported : raw.length ? page + 1 : page;'],
  ['if (!list.length) return { result: fail(site, "这个分类下没有返回内容", ms), pageCount };','if (!list.length && !year) return { result: fail(site, "这个分类下没有返回内容", ms), pageCount };'],
  ['        list\n      },\n      pageCount\n', '        list\n      },\n      knownYears, pageCount\n'],
  ['async function browseCategory(bucket, sub = "", page = 1) {','async function browseCategory(bucket, sub = "", page = 1, year = "") {\n  if(year && releaseYear(year)!==year) throw Error("无效年份");'],
  ['await browseSite(job.site, job.ids, page, limit)','await browseSite(job.site, job.ids, page, limit, year)'],
  ['if (!list.length) {\n      results.push(\n        slot.results.find','if (!list.length && !(year && ok.length)) {\n      results.push(\n        slot.results.find'],
  ['const pageCount = Math.max(page, ...siteDepth);\n  return { page, pageCount, bucket, sub, results };','const pageCount=Math.max(page,...(year?pages.map(p=>p.pageCount):siteDepth));\n  return {page,pageCount,bucket,sub,results,knownYears:[...new Set(pages.flatMap(p=>p.knownYears??[]))]};'],
  ['(_e, bucket, sub, page) => browseCategory(bucket, sub, page)','(_e, bucket, sub, page, year) => browseCategory(bucket, sub, page, year)']
 ]);
 patch(renderer,[
  ['function prefetchKey(bucket, sub, page) {\n  return '+String.fromCharCode(96)+'${bucket}::${sub}::${page}'+String.fromCharCode(96)+';', 'function prefetchKey(bucket, sub, page, year) {\n  return JSON.stringify([bucket,sub,page,year]);'],
  ['function startBrowsePrefetch(bucket, sub, page, pageCount)', 'function startBrowsePrefetch(bucket, sub, page, pageCount, year)'],
  ['const key = prefetchKey(bucket, sub, page);','const key = prefetchKey(bucket, sub, page, year);'],
  ['const promise = window.api.category.browse(bucket, sub, page);','const promise = window.api.category.browse(bucket, sub, page, year);'],
  ['function takeBrowsePrefetch(bucket, sub, page)', 'function takeBrowsePrefetch(bucket, sub, page, year)'],
  ['!== prefetchKey(bucket, sub, page)', '!== prefetchKey(bucket, sub, page, year)'],
  ['async browseCategory(bucket, sub = "") {', 'async browseCategory(bucket, sub = "", year = "") {'],
  ['set({ browse: { ...emptyBrowse(), bucket, sub, running: true } });','const prev=get2().browse;\n    const knownYears=prev.bucket===bucket && prev.sub===sub ? prev.knownYears??[] : [];\n    set({browse:{...emptyBrowse(),bucket,sub,year,knownYears,running:true}});'],
  ['await window.api.category.browse(bucket, sub, 1);','await window.api.category.browse(bucket, sub, 1, year);'],
  ['results: page.results\n        }','results: page.results,\n          knownYears:[...new Set([...knownYears,...page.knownYears])]\n        }'],
  ['startBrowsePrefetch(bucket, sub, page.page + 1, page.pageCount);','startBrowsePrefetch(bucket, sub, page.page + 1, page.pageCount, year);'],
  ['takeBrowsePrefetch(current.bucket, current.sub, next) ?? window.api.category.browse(current.bucket, current.sub, next)','takeBrowsePrefetch(current.bucket, current.sub, next, current.year) ?? window.api.category.browse(current.bucket, current.sub, next, current.year)'],
  ['results: [...byKey.values()]','results:[...byKey.values()],knownYears:[...new Set([...(s2.browse.knownYears??[]),...resolved.knownYears])]'],
  ['Math.max(current.pageCount, resolved.pageCount)\n      );','Math.max(current.pageCount, resolved.pageCount),current.year\n      );'],
  ['const visible = siteFilter ? merged.filter','const visible = !isBrowsing && siteFilter ? merged.filter'],
  ['if (!atBottom || !canLoadMore || browse.loadingMore) return;', 'if (browse.year || !atBottom || !canLoadMore || browse.loadingMore) return;'],
  ['[atBottom, canLoadMore, browse.loadingMore, browse.page, browseMore]', '[atBottom, canLoadMore, browse.loadingMore, browse.page, browse.year,browseMore]'],
  ['function Search() {',releaseYear.toString()+'\n'+yearChoices.toString()+'\nfunction Search() {'],
  ['jsxRuntimeExports.jsx(SubBar, {}) : null,','jsxRuntimeExports.jsx(SubBar, {}) : null,\n        usable.length && isBrowsing && browse.bucket ? jsxRuntimeExports.jsxs("label",{className:"chips sub-bar",children:["年份",jsxRuntimeExports.jsxs("select",{"aria-label":"年份",className:"btn btn-sm",value:browse.year||"",onChange:e=>void browseCategory(browse.bucket,browse.sub,e.target.value),children:[jsxRuntimeExports.jsx("option",{value:"",children:"全部年份"}),...yearChoices(browse.knownYears??[],browse.year,new Date().getFullYear()).map(y=>jsxRuntimeExports.jsx("option",{value:y,children:y},y))]})]}) : null,'],
  ['busy ? "正在加载…" : "这里还没有内容"','busy ? "正在加载…" : isBrowsing && browse.year ? (browse.page < browse.pageCount ? "已加载页暂无该年份影片" : "该年份暂无影片") : "这里还没有内容"'],
  ['"换个分类试试，或者到「影视源」页测试站点是否可用。"','(browse.year ? "可选择其他年份或全部年份；片源未标注年份的影片只出现在全部年份。" : "换个分类试试，或者到「影视源」页测试站点是否可用。")'],
  ['browse.page < browse.pageCount ? /* @__PURE__ */ jsxRuntimeExports.jsxs("span",','browse.page < browse.pageCount && browse.year ? jsxRuntimeExports.jsx("button",{type:"button",className:"btn btn-sm",onClick:()=>void browseMore(),children:"加载下一页 · "+browse.page+" / "+browse.pageCount}) : browse.page < browse.pageCount ? /* @__PURE__ */ jsxRuntimeExports.jsxs("span",'],
  ['info2?.version ?? "0.1.1"', 'info2?.version ?? '+JSON.stringify(version)]
 ]);
 const pkg=JSON.parse(changes.get("package.json"));
 pkg.version=version;
 changes.set("package.json",JSON.stringify(pkg,null,2)+"\n");
}
