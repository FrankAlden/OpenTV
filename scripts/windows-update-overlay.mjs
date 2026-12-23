import {createUpdatePolicy,startWindowsUpdates} from "./windows-update-runtime.mjs";
export function applyUpdateOverlay(changes,version){
  const m="out/main/index.js",r="out/renderer/assets/index-gjyGiPB_.js",p="out/preload/index.js";
  function patch(file,before,after){const s=changes.get(file);if(!s||s.indexOf(before)<0||s.indexOf(before)!==s.lastIndexOf(before))throw Error("Update overlay mismatch: "+before);changes.set(file,s.replace(before,()=>after));}
  patch(m,"  await createWindow();\n  electron.app.on", "  await createWindow();\n  ("+startWindowsUpdates.toString()+")(electron,require,("+createUpdatePolicy.toString()+")(),()=>mainWindow);\n  electron.app.on");
  patch(p,"const api = {","const api = {\n  checkRelease:()=>electron.ipcRenderer.invoke(\"opentv:check-release\"),");
  patch(r,'jsxRuntimeExports.jsx("span", { className: "opentv-version mono", title: "OpenTV 版本", children: "v" + (info2?.version ?? "0.1.2") })',
    'jsxRuntimeExports.jsx("button", { type:"button", className: "opentv-version mono", title:"检查 OpenTV 更新", "aria-label":"检查 OpenTV 更新", onClick:()=>void window.api.checkRelease(), children: "v" + (info2?.version ?? '+JSON.stringify(version)+') })');
  const pkg=JSON.parse(changes.get("package.json"));pkg.version=version;changes.set("package.json",JSON.stringify(pkg,null,2)+"\n");
}
