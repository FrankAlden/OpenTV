<p align="center">
  <a href="https://frankalden.github.io/OpenTV/"><img src="assets/opentv.png" width="80" height="80" alt="OpenTV 官网"></a>
</p>

<h1 align="center">OpenTV</h1>

<p align="center">
  <strong>免费开源的 Windows 影视播放器</strong><br>
  看电影、追电视剧、看电视直播。搜一次片名，多个片源一起找，看到一半下次接着看。
</p>

<p align="center">
  <a href="https://github.com/FrankAlden/OpenTV/releases/download/v0.1.1/OpenTV-v0.1.1-Windows-x64-Setup.exe"><img src="assets/download-setup.svg" width="238" alt="下载 Windows x64 安装包，116.4 MB"></a>
  &nbsp;
  <a href="https://github.com/FrankAlden/OpenTV/releases/download/v0.1.1/OpenTV-v0.1.1-Windows-x64.zip"><img src="assets/download-zip.svg" width="238" alt="下载 Windows x64 免安装版 ZIP，175.6 MB"></a>
</p>

<p align="center">
  <a href="https://frankalden.github.io/OpenTV/">官方网站</a> ·
  <a href="https://frankalden.github.io/OpenTV/assets/demo.mp4">18 秒演示</a> ·
  <a href="https://github.com/FrankAlden/OpenTV/releases">全部版本</a> ·
  <a href="https://github.com/FrankAlden/OpenTV/issues">反馈问题</a>
</p>

[![OpenTV 首页，可从右侧继续观看，也可在下方浏览近期更新的影片](docs/assets/home.webp)](https://frankalden.github.io/OpenTV/#features)

## 下载与安装

当前版本 **v0.1.1**，适用于 **Windows x64**。在手机上看到本页，可以把 [OpenTV 官网](https://frankalden.github.io/OpenTV/) 发到电脑上打开。

| 版本 | 怎样使用 | SHA-256 |
| --- | --- | --- |
| [中文安装版 EXE](https://github.com/FrankAlden/OpenTV/releases/download/v0.1.1/OpenTV-v0.1.1-Windows-x64-Setup.exe) | 双击安装包，选择安装位置，完成后从开始菜单打开 OpenTV。 | [安装包校验值](https://github.com/FrankAlden/OpenTV/releases/download/v0.1.1/OpenTV-v0.1.1-Windows-x64-Setup.exe.sha256) |
| [免安装版 ZIP](https://github.com/FrankAlden/OpenTV/releases/download/v0.1.1/OpenTV-v0.1.1-Windows-x64.zip) | 完整解压到可写的文件夹，双击 `OpenTV.exe`。 | [压缩包校验值](https://github.com/FrankAlden/OpenTV/releases/download/v0.1.1/OpenTV-v0.1.1-Windows-x64.zip.sha256) |

如果直链打不开，请到 [v0.1.1 发布页](https://github.com/FrankAlden/OpenTV/releases/tag/v0.1.1) 的 **Assets** 中选安装包或 ZIP。GitHub 的 **Code / Download ZIP** 下载的是项目源代码。

<details>
<summary>如何核对下载文件？</summary>

本版安装包尚未进行 Windows 代码签名。打开下载目录，在 PowerShell 运行对应命令，把输出的 SHA-256 与上表中的校验值比对。若不一致，请勿运行。

```powershell
Get-FileHash .\OpenTV-v0.1.1-Windows-x64-Setup.exe -Algorithm SHA256
Get-FileHash .\OpenTV-v0.1.1-Windows-x64.zip -Algorithm SHA256
```

</details>

## 打开 OpenTV 以后

- **找片**　输入电影、电视剧或动漫名称，按回车同时搜索多个影视源。同名结果会合并，点开就能选集、选线路。
- **追剧**　从首页右侧的「继续观看」接着上次的进度播放。在「收藏与历史」中管理观看记录，单独清空搜索历史不会影响续播。
- **看直播**　在「电视直播」右侧按频道分组换台。同一频道有多条线路时，OpenTV 会参考起播速度和缓冲情况自动选线，也可以手动切换。
- **换主题**　打开「设置」中的「通用」，选择深色或浅色模式。

| 分类浏览 | 电视直播 |
| --- | --- |
| [![按分类和类型筛选电影、电视剧或动漫](docs/assets/catalog.webp)](docs/assets/catalog.webp) | [![在直播播放器右侧选择频道和换台](docs/assets/live.webp)](docs/assets/live.webp) |

截图和演示使用示例片库。OpenTV 播放器免费，无需注册 OpenTV 账号。第三方片源决定可用内容和访问条件，请使用有权访问的内容。

## 片源与记录

**怎样添加片源？** 在「设置」的「配置源」中点击「选择文件…」导入本地 JSON，或填入订阅地址，添加并同步。支持 TVBox 标准 JSON 和 `tvbox-desktop/1` 格式。随包附有 `public-vod.json` 示例。直播可在配置的 `lives` 字段中引用 M3U 或 TXT 频道列表。

**片源没有响应怎么办？** 打开「影视源」测试站点，停用异常站点或更换配置。直播卡顿时，可以在当前频道切换可用线路。

**怎样升级或换电脑？** 退出程序，先备份旧程序目录里的 `data/`。将它复制到新的 `OpenTV.exe` 旁边再启动。若目标位置已有记录，请先另行备份。

<details>
<summary>从仓库复现构建</summary>

本仓库保留了 OpenTV 的修改补丁、图标和构建脚本。准备 Node.js 20 或更新版本、npm、Git 和解压后的 [TVBox Desktop v0.1.0 便携包](https://github.com/hgtuj5688/tvbox-desktop/releases/tag/v0.1.0)。

```powershell
npm.cmd ci --ignore-scripts
node scripts/build-opentv.mjs "C:\path\to\TVBox Desktop"
```

生成的程序位于 `dist/OpenTV-v0.1.1-Windows-x64/`。

若要复现安装包，请将本页发布的原始便携版 ZIP 放入 `dist/`，使用 PowerShell 7 和 NSIS 3。在仓库根目录运行以下命令。脚本会先核对 ZIP 的 SHA-256，打包时不会读取本机的播放器目录或观看记录。

```powershell
./scripts/build-installer.ps1 -MakeNSIS "C:\path\to\NSIS\makensis.exe"
```

</details>

## 致谢与许可

OpenTV 基于 [hgtuj5688/tvbox-desktop](https://github.com/hgtuj5688/tvbox-desktop) v0.1.0，沿用 [MIT 许可证](LICENSE)。感谢上游作者和贡献者。
