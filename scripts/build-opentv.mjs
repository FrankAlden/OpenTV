import fs from "node:fs";
import path from "node:path";
import os from "node:os";
import {applyUpdateOverlay} from "./windows-update-overlay.mjs";
import {applyDanmaku} from "./windows-danmaku.mjs";
import {applyLive} from "./windows-live.mjs";
import {applySearch} from "./windows-search.mjs";
import {applyYearFilter, baseVersion} from "./windows-year-filter.mjs";
import crypto from "node:crypto";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { Data, NtExecutable, NtExecutableResource, Resource } from "resedit";

function expect(condition, reason) {
  if (!condition) throw new Error(reason);
}
function sha256(data) {
  return crypto.createHash('sha256').update(data).digest('hex');
}
function readArchive(bytes) {
  const headerLength = bytes.readUInt32LE(4);
  const metadataLength = bytes.readUInt32LE(12);
  const dataStart = 8 + headerLength;
  expect(bytes.readUInt32LE(0) === 4 && headerLength === bytes.readUInt32LE(8) + 4 && 16 + metadataLength <= dataStart, 'Invalid ASAR header.');
  const header = JSON.parse(bytes.toString('utf8', 16, 16 + metadataLength));
  const records = new Map();
  function walk(folder, prefix) {
    for (const [name, entry] of Object.entries(folder.files)) {
      const fullPath = prefix ? prefix + '/' + name : name;
      if (entry.files) walk(entry, fullPath);
      else records.set(fullPath, entry);
    }
  }
  walk(header, '');
  function data(name) {
    const entry = records.get(name);
    expect(entry && !entry.unpacked && !entry.link && typeof entry.offset === 'string', 'Missing packed file: ' + name);
    const start = dataStart + Number(entry.offset);
    expect(Number.isSafeInteger(start) && start >= dataStart && start + entry.size <= bytes.length, 'Invalid packed file: ' + name);
    return bytes.subarray(start, start + entry.size);
  }
  return { records, header, dataStart, data };
}
function replaceOnce(input, before, after) {
  const index = input.indexOf(before);
  expect(index >= 0 && input.indexOf(before, index + before.length) === -1, 'Expected one occurrence of ' + before);
  return input.slice(0, index) + after + input.slice(index + before.length);
}

function buildArchive(original, files) {
  const unpacked = readArchive(original);
  const { records, header, dataStart } = unpacked;
function integrityFor(bytes, blockSize) {
  const blocks = [];
  for (let offset = 0; offset < bytes.length; offset += blockSize) {
    blocks.push(sha256(bytes.subarray(offset, offset + blockSize)));
  }
  return { algorithm: 'SHA256', hash: sha256(bytes), blockSize, blocks };
}
const changes = [...files].map(([name, text]) => {
  const record = records.get(name);
  const oldBytes = unpacked.data(name);
  const info = record.integrity;
  expect(info?.algorithm === 'SHA256' && sha256(oldBytes) === info.hash, 'Original file failed verification: ' + name);
  const start = Number(record.offset);
  return { name, start, end: start + record.size, bytes: Buffer.from(text, 'utf8'), blockSize: info.blockSize };
}).sort((a, b) => a.start - b.start);
for (const [name, record] of records) {
  if (typeof record.offset !== 'string') continue;
  const start = Number(record.offset);
  let delta = 0;
  for (const change of changes) if (change.end <= start) delta += change.bytes.length - (change.end - change.start);
  record.offset = String(start + delta);
  const change = changes.find(change => change.name === name);
  if (change) {
    record.size = change.bytes.length;
    record.integrity = integrityFor(change.bytes, change.blockSize);
  }
}
const metadata = Buffer.from(JSON.stringify(header), 'utf8');
const payloadSize = Math.ceil((4 + metadata.length) / 4) * 4;
const prefix = Buffer.alloc(12 + payloadSize);
prefix.writeUInt32LE(4, 0);
prefix.writeUInt32LE(payloadSize + 4, 4);
prefix.writeUInt32LE(payloadSize, 8);
prefix.writeUInt32LE(metadata.length, 12);
metadata.copy(prefix, 16);
const segments = [prefix];
let offset = 0;
for (const change of changes) {
  expect(offset <= change.start, 'ASAR changes overlap.');
  segments.push(original.subarray(dataStart + offset, dataStart + change.start), change.bytes);
  offset = change.end;
}
segments.push(original.subarray(dataStart + offset));
const patched = Buffer.concat(segments);
const oldArchive = readArchive(original);
const newArchive = readArchive(patched);
expect(newArchive.records.size === oldArchive.records.size, 'ASAR file inventory changed.');
for (const [name, record] of oldArchive.records) {
  const next = newArchive.records.get(name);
  expect(next, 'Packaged file missing: ' + name);
  if (record.unpacked || record.link || typeof record.offset !== 'string') {
    expect(JSON.stringify(next) === JSON.stringify(record), 'Unpacked file metadata changed: ' + name);
    continue;
  }
  const bytes = newArchive.data(name);
  if (files.has(name)) {
    expect(bytes.equals(Buffer.from(files.get(name), 'utf8')), 'Patched file failed round-trip verification: ' + name);
    expect(sha256(bytes) === next.integrity.hash, 'Patched file hash mismatch: ' + name);
  } else {
    expect(bytes.equals(oldArchive.data(name)), 'Unrelated packed file changed: ' + name);
  }
}

  return patched;
}

const root = fileURLToPath(new URL("../", import.meta.url));
const { version } = JSON.parse(fs.readFileSync(path.join(root, "package.json"), "utf8"));
const upstream = path.resolve(process.argv[2] || ".");
const output = path.resolve(process.argv[3] || path.join(root, "dist", `OpenTV-v${version}-Windows-x64`));
const baseline = path.join(upstream, "resources", "app.asar");
if (!process.argv[2] || !fs.existsSync(baseline)) {
  console.error("用法：node scripts/build-opentv.mjs <解压后的 TVBox Desktop v0.1.0 目录> [输出目录]");
  process.exit(1);
}
expect(!fs.existsSync(output), "输出目录已存在，请指定一个新目录。");
expect(fs.existsSync(path.join(upstream, "TVBox Desktop.exe")), "上游便携包缺少 TVBox Desktop.exe。");
const original = fs.readFileSync(baseline);
expect(sha256(original) === "4c65c0c55585243840aada8b03b1ab84ebd5f7e947f0c069b17a27f9f072db8e", "上游 app.asar 与 TVBox Desktop v0.1.0 发布包不匹配。");
const changedFiles = [
  "out/main/index.js",
  "out/renderer/assets/index-Bif4ebnn.css",
  "out/renderer/assets/index-gjyGiPB_.js",
  "out/renderer/index.html",
  "package.json"
];
const originalArchive = readArchive(original);
const scratch = fs.mkdtempSync(path.join(os.tmpdir(), "opentv-build-"));
let stagedOutput;
let outputParent;
try {
  for (const file of changedFiles) {
    const target = path.join(scratch, file);
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target, originalArchive.data(file));
  }
  const patchFile = path.join(root, "patches", `opentv-v${baseVersion}.patch`);
  const result = spawnSync("git", ["-c", "core.autocrlf=false", "apply", "--whitespace=nowarn", patchFile], { cwd: scratch, encoding: "utf8" });
  expect(result.status === 0, result.error?.message || result.stderr || "无法应用 OpenTV 补丁。");
  const changes = new Map(changedFiles.map(file => [file, fs.readFileSync(path.join(scratch, file), "utf8")]));
  expect(JSON.parse(changes.get("package.json")).version === baseVersion, "应用版本与构建版本不匹配。");
  const verifiedBase = buildArchive(original, changes);
  expect(sha256(verifiedBase) === "3774b01c1c459e00ee43333533b0d157632f74f382213089b101a01472ca484c", "构建的 app.asar 与已验证版本不匹配。");
  applyYearFilter(changes, originalArchive, "0.1.2");
  const yearRelease = buildArchive(original, changes);
  expect(sha256(yearRelease) === "077b6bb164f1874b4336adc78cf4a379cf1e1dc087f13e62af47d4a0b8c1fd27", "Unexpected year-filter release hash.");
  const previous = new Map(changes);
  applyUpdateOverlay(previous,"0.1.3");
  const updateRelease = buildArchive(original,previous);
  expect(sha256(updateRelease) === "5112d76da21eaca5aa1c35b9daffee1ce667a4a4d821c22bb36c7dd90688a9c8","Unexpected update-candidate archive hash.");
  const danmaku = new Map(changes);
  applyUpdateOverlay(danmaku,"0.1.4");
  applyDanmaku(danmaku);
  const danmakuRelease = buildArchive(original,danmaku);
  expect(sha256(danmakuRelease) === "fec5a68915a01e19c069bed67cd8fa097781f2d980002583c616689b7eacc32f","Unexpected v0.1.4 archive hash.");
  const asset = name => JSON.parse(fs.readFileSync(path.join(root,"tv/app/src/main/assets",name),"utf8"));
  const {lives,sites}=asset("default.json");
  const upgrade=(files,target)=>{
    applyUpdateOverlay(files,target);
    applyDanmaku(files);
    applyLive(files,lives.filter(s=>s.url!=="https://live.zbds.top/tv/iptv4.txt"));
  };
  const live=new Map(changes);
  upgrade(live,"0.1.5");
  expect(sha256(buildArchive(original,live)) === "c3adecb6b48b931022335649a5e97c1aed72bb2307960f69b22351de630f78dc","Unexpected live archive hash.");
  upgrade(changes,version);
  applySearch(changes,{sites,aliases:asset("search-aliases.json"),extras:JSON.parse(fs.readFileSync(path.join(root,"examples/public-vod.json"),"utf8"))});
  const openTv = buildArchive(original,changes);
  expect(sha256(openTv) === "2137aaba835656e42ad4b17f4d2f3f205dac0555f122cfc68d6381ae24941462","Unexpected search archive hash: "+sha256(openTv));
  const executable = NtExecutable.from(fs.readFileSync(path.join(upstream, "TVBox Desktop.exe")));
  const resources = NtExecutableResource.from(executable);
  const iconGroups = Resource.IconGroupEntry.fromEntries(resources.entries);
  expect(iconGroups.length === 1, "上游程序图标组与预期不符。");
  const [iconGroup] = iconGroups;
  const ico = Data.IconFile.from(fs.readFileSync(path.join(root, "assets", "opentv.ico")));
  Resource.IconGroupEntry.replaceIconsForResource(resources.entries, iconGroup.id, iconGroup.lang, ico.icons.map(icon => icon.data));
  const versionInfo = Resource.VersionInfo.fromEntries(resources.entries);
  expect(versionInfo.length === 1, "上游程序版本信息与预期不符。");
  const [metadata] = versionInfo;
  metadata.setFileVersion(version);
  metadata.setProductVersion(version);
  for (const language of metadata.getAllLanguagesForStringValues()) {
    metadata.setStringValues(language, {
      FileDescription: "OpenTV",
      ProductName: "OpenTV",
      FileVersion: version,
      ProductVersion: version
    });
  }
  metadata.outputToResourceEntries(resources.entries);
  resources.outputResource(executable);

  fs.mkdirSync(path.dirname(output), { recursive: true });
  outputParent = fs.realpathSync(path.dirname(output));
  stagedOutput = fs.mkdtempSync(path.join(outputParent, ".opentv-package-"));
  fs.mkdirSync(path.join(stagedOutput, "resources"));
  fs.writeFileSync(path.join(stagedOutput, "OpenTV.exe"), Buffer.from(executable.generate()));
  for (const file of fs.readdirSync(upstream, { withFileTypes: true })) {
    if (!file.isFile()) continue;
    if (/\.(dll|pak|dat|bin)$/i.test(file.name) || /^(?:LICENSE\.electron\.txt|LICENSES\.chromium\.html|vk_swiftshader_icd\.json)$/.test(file.name)) {
      fs.copyFileSync(path.join(upstream, file.name), path.join(stagedOutput, file.name));
    }
  }
  const upstreamLocales = path.join(upstream, "locales");
  fs.mkdirSync(path.join(stagedOutput, "locales"));
  for (const file of fs.readdirSync(upstreamLocales, { withFileTypes: true })) {
    if (file.isFile() && file.name.endsWith(".pak")) {
      fs.copyFileSync(path.join(upstreamLocales, file.name), path.join(stagedOutput, "locales", file.name));
    }
  }
  fs.writeFileSync(path.join(stagedOutput, "resources", "app.asar"), openTv);
  for (const file of ["opentv.png", "opentv.ico"]) {
    fs.copyFileSync(path.join(root, "assets", file), path.join(stagedOutput, "resources", file));
  }
  for (const file of ["LICENSE", "README.md"]) {
    fs.copyFileSync(path.join(root, file), path.join(stagedOutput, file));
  }
  const publicSources = path.join(root, "examples", "public-vod.json");
  if (fs.existsSync(publicSources)) fs.copyFileSync(publicSources, path.join(stagedOutput, "public-vod.json"));
  const verifiedStage = fs.realpathSync(stagedOutput);
  expect(/^\.opentv-package-[a-zA-Z0-9]{6}$/.test(path.relative(outputParent, verifiedStage)), "便携包暂存目录异常。");
  fs.renameSync(verifiedStage, path.join(outputParent, path.basename(output)));
  console.log("OpenTV.exe 已构建到 " + output);
} finally {
  const rootPath = fs.realpathSync(os.tmpdir());
  const targetPath = fs.realpathSync(scratch);
  const name = path.relative(rootPath, targetPath);
  if (/^opentv-build-[a-zA-Z0-9]{6}$/.test(name)) fs.rmSync(targetPath, { recursive: true, maxRetries: 3 });
  if (stagedOutput && fs.existsSync(stagedOutput)) {
    const verifiedStage = fs.realpathSync(stagedOutput);
    if (/^\.opentv-package-[a-zA-Z0-9]{6}$/.test(path.relative(outputParent, verifiedStage))) {
      fs.rmSync(verifiedStage, { recursive: true, maxRetries: 3 });
    }
  }
}
