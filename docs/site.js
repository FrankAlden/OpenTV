"use strict";

const features = {
  home: ["首页记住每部影片的播放进度。下次打开，点一下就能接着看。", "首页右侧的继续观看列表和进度条"],
  catalog: ["选电影、电视剧或动漫，再按类型筛选。点开海报就能查看详情。", "分类浏览页，左侧为分类栏，右侧显示影片海报"],
  result: ["片名打错一个字也有机会搜到。同一部影片只显示一张海报，可以切换片源。", "搜索结果将两个片源的《暮色来信》合并为一项"],
  live: ["在画面右侧点选频道。OpenTV 会根据起播速度和缓冲情况优先选择线路。", "电视直播页面，播放器右侧是分组和频道列表"]
};
const choices = document.querySelectorAll("[data-view]");
const preview = document.querySelector("#preview");
const expand = document.querySelector("#expand");
const detail = document.querySelector("#detail");
const watch = document.querySelector("#watch");
const dialog = document.querySelector("#viewer");
const media = dialog.querySelector(".media");
const regularClick = event => !(event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || event.button);

for (const choice of choices) {
  choice.addEventListener("click", event => {
    if (!regularClick(event)) return;
    event.preventDefault();
    for (const other of choices) other.removeAttribute("aria-current");
    choice.setAttribute("aria-current", "true");
    const [caption, alt] = features[choice.dataset.view];
    detail.textContent = caption;
    preview.alt = alt;
    preview.src = expand.href = choice.href;
  });
}

if (typeof dialog.showModal === "function") {
  const show = (title, content) => {
    dialog.querySelector("strong").textContent = title;
    media.replaceChildren(content);
    dialog.showModal();
  };
  const tvExpand = document.querySelector("#tv-expand");
  for (const phone of document.querySelectorAll(".phones a")) {
    phone.addEventListener("click", event => {
      if (!regularClick(event)) return;
      event.preventDefault();
      const image = new Image();
      image.className = "portrait";
      image.src = phone.href;
      image.alt = phone.querySelector("img").alt;
      show("OpenTV · " + phone.getAttribute("aria-label").replace("放大查看", ""), image);
    });
  }
  tvExpand.addEventListener("click", event => {
    if (!regularClick(event)) return;
    event.preventDefault();
    const image = new Image();
    image.src = tvExpand.href;
    image.alt = tvExpand.querySelector("img").alt;
    show("OpenTV 电视版 · 首页（示例）", image);
  });
  expand.addEventListener("click", event => {
    if (!regularClick(event)) return;
    event.preventDefault();
    const image = new Image();
    image.src = preview.src;
    image.alt = preview.alt;
    const feature = document.querySelector("[data-view][aria-current]").textContent;
    show("OpenTV · " + feature + "（示例）", image);
  });
  watch.addEventListener("click", event => {
    if (!regularClick(event)) return;
    event.preventDefault();
    const video = document.createElement("video");
    video.src = watch.href;
    video.controls = true;
    video.playsInline = true;
    video.muted = true;
    video.setAttribute("aria-label", "演示分类浏览、多源搜索、续播及电视换台，视频自带字幕");
    show("OpenTV 电脑版演示 · 示例片库", video);
    video.play().catch(() => { /* Native controls remain available. */ });
  });
  dialog.querySelector("button").addEventListener("click", () => dialog.close());
  dialog.addEventListener("click", event => {
    if (event.target === dialog) dialog.close();
  });
  dialog.addEventListener("close", () => {
    media.querySelector("video")?.pause();
    media.replaceChildren();
  });
}

const homepage = document.querySelector('link[rel="canonical"]').href;
for (const button of document.querySelectorAll("[data-copy]")) {
  const label = button.querySelector("span");
  const original = label.textContent;
  let restore;
  button.hidden = false;
  label.setAttribute("aria-live", "polite");
  button.addEventListener("click", async () => {
    clearTimeout(restore);
    try {
      await navigator.clipboard.writeText(homepage);
      label.textContent = "官网链接已复制";
      restore = setTimeout(() => { label.textContent = original; }, 2500);
    } catch {
      window.prompt("复制 OpenTV 官网链接", homepage);
    }
  });
}
