<p align="center">
  <a href="https://frankalden.github.io/OpenTV/"><img src="assets/opentv.png" width="80" height="80" alt="OpenTV 官网"></a>
</p>

<h1 align="center">OpenTV</h1>

<p align="center">
  <strong>免费开源的影视播放器 · 安卓手机、Android TV 和 Windows</strong><br>
  在手机、电视和电脑上看电影、追电视剧、看直播。搜一次片名，同时查找多个片源，回到同一台设备就能接着看。
</p>

<p align="center">
  <a href="https://github.com/FrankAlden/OpenTV/releases/download/mobile-v0.1.8/OpenTV-Mobile-v0.1.8.apk"><img src="assets/download-mobile.svg" width="238" alt="下载 OpenTV 安卓手机版 APK，4.31 MB"></a>
  &nbsp;
  <a href="https://github.com/FrankAlden/OpenTV/releases/download/tv-v0.1.8/OpenTV-TV-v0.1.8.apk"><img src="assets/download-tv.svg" width="238" alt="下载 OpenTV 安卓电视版 APK，32 位和 64 位通用，4.27 MB"></a>
</p>
<p align="center">
  <a href="https://github.com/FrankAlden/OpenTV/releases/download/v0.1.8/OpenTV-v0.1.8-Windows-x64-Setup.exe"><img src="assets/download-setup.svg" width="238" alt="下载 Windows x64 安装包"></a>
  &nbsp;
  <a href="https://github.com/FrankAlden/OpenTV/releases/download/v0.1.8/OpenTV-v0.1.8-Windows-x64.zip"><img src="assets/download-zip.svg" width="238" alt="下载 Windows x64 免安装版 ZIP"></a>
</p>

<p align="center">
  <a href="https://frankalden.github.io/OpenTV/">官方网站</a> ·
  <a href="https://frankalden.github.io/OpenTV/#mobile-guide">手机扫码安装</a> ·
  <a href="https://frankalden.github.io/OpenTV/#tv-guide">电视安装指南</a> ·
  <a href="https://frankalden.github.io/OpenTV/assets/demo.mp4">电脑版演示</a> ·
  <a href="https://github.com/FrankAlden/OpenTV/releases">全部版本</a> ·
  <a href="https://github.com/FrankAlden/OpenTV/issues">反馈问题</a>
</p>

## 下载与安装

### 片名纠错（v0.1.8）

试试搜「阿妈的情书」。如果片源收录了《给阿嬷的情书》，即使把「嬷」写成了「妈」，也有机会找到它。

OpenTV 先搜索原词。对于包含至少四个汉字的中文片名，结果不足时会尝试相近的片名，或用片名的开头、结尾补查。支持部分单字纠错，数字、季数和上下部标记会保留。相似片名不会仅因相差一个字就合并。每个影视源最多查询三次，原词和补查词只发给已启用的站点。

### 搜索结果合并与选源

试试直接搜「哈利波特」。省略间隔号或空格也能匹配，输入年份可以优先找对应版本。搜索支持部分中英文别名，并把正片排在预告和解说前面。

同一部作品在不同站点标为「国语版」「原声版」或「4K」时，搜索页会尽量合并成一张海报，保留可选片源。不同年份的翻拍、不同季、上下部、预告和解说分开显示。遇到缺少年份或分类的结果，只有能确定对应版本时才会并入已知版本。

**切换片源**　手机长按海报，电视长按遥控器确认键，电脑进入详情页选源。三端默认使用 8 个影视源，使用自定义配置时按你的配置搜索。

### 直播换线改进（v0.1.5）

同一频道的不同名称会归到一起，例如 CCTV-17 HD 和 CCTV17。CCTV5 与 CCTV5+ 仍分开显示。遇到直播源拒绝访问时，播放器会尝试备用线路，优先考虑不同服务器，并兼容部分没有 .m3u8 后缀的直播地址。

Windows 默认订阅为央视和卫视补充了两个公开列表。线路体检会尝试读取视频分片，未能验证的线路可以手动尝试。实际画质和稳定性取决于节目源与网络。

### 三端点播弹幕（v0.1.4）

手机轻点画面，电视按上下键，Windows 内置播放器移到控制栏，选择「弹幕」并主动开启。发送时，文字与播放时间点对同一房间的观众公开。暂停、拖动、换集时，弹幕随视频时间同步。可调透明度、提前或延后显示、撤回本机在本集的上一条弹幕，也可举报并隐藏。

弹幕默认关闭。开启后，客户端按规范化片名、年份和集号计算房间标识，连接[独立弹幕服务](https://opentv-danmaku.wholebadger.chatgpt.site)。服务不会收到播放地址。不同片源的片名、年份或集数不一致时可能分房，重剪版本需自行校准。同集按进度回放，约 15 秒拉取一次，显示最近 90 天内最新的 1000 条，过密时会略过部分文字。每条不超过 60 字，请勿发送个人信息。直播和外部播放器暂不支持。

**安卓老用户升级**　手机和 TV 的 v0.1.2 及更高正式版可在设置中选择「检查更新 → 下载并更新」。早期版本或在线检查失败时，请下载对应 APK 直接覆盖安装，无需卸载。

**Windows 老用户升级**　v0.1.3 起可点击版本号检查更新。请从发布页手动下载安装，升级前退出 OpenTV 并备份程序目录里的 `data` 文件夹。安装版使用原安装目录，便携版解压到新目录后复制旧版的 `data` 文件夹。

安卓手机选 **Mobile**，安卓电视和盒子选 **TV**。两个版本均为 **v0.1.8**，支持 Android 6.0 及以上。电脑版 **v0.1.8** 支持 Windows x64。

| 版本 | 怎样使用 | SHA-256 |
| --- | --- | --- |
| [安卓手机版 APK](https://github.com/FrankAlden/OpenTV/releases/download/mobile-v0.1.8/OpenTV-Mobile-v0.1.8.apk) | 用手机浏览器下载，打开 `OpenTV-Mobile-v0.1.8.apk`，按系统提示安装。也可从[官网直接下载](https://frankalden.github.io/OpenTV/downloads/OpenTV-Mobile-v0.1.8.apk)。 | [手机版校验值](https://github.com/FrankAlden/OpenTV/releases/download/mobile-v0.1.8/OpenTV-Mobile-v0.1.8.apk.sha256) |
| [安卓电视版 APK（32 位和 64 位通用）](https://github.com/FrankAlden/OpenTV/releases/download/tv-v0.1.8/OpenTV-TV-v0.1.8.apk) | 电视浏览器直接下载，或把 APK 复制到 U 盘，在电视或盒子的文件管理器中打开安装。 | [APK 校验值](https://github.com/FrankAlden/OpenTV/releases/download/tv-v0.1.8/OpenTV-TV-v0.1.8.apk.sha256) |
| [中文安装版 EXE](https://github.com/FrankAlden/OpenTV/releases/download/v0.1.8/OpenTV-v0.1.8-Windows-x64-Setup.exe) | 双击安装包，选择安装位置，完成后从开始菜单打开 OpenTV。 | [安装包校验值](https://github.com/FrankAlden/OpenTV/releases/download/v0.1.8/OpenTV-v0.1.8-Windows-x64-Setup.exe.sha256) |
| [免安装版 ZIP](https://github.com/FrankAlden/OpenTV/releases/download/v0.1.8/OpenTV-v0.1.8-Windows-x64.zip) | 完整解压到可写的文件夹，双击 `OpenTV.exe`。 | [压缩包校验值](https://github.com/FrankAlden/OpenTV/releases/download/v0.1.8/OpenTV-v0.1.8-Windows-x64.zip.sha256) |

如果直链打不开，请在[手机版发布页](https://github.com/FrankAlden/OpenTV/releases/tag/mobile-v0.1.8)、[电视版发布页](https://github.com/FrankAlden/OpenTV/releases/tag/tv-v0.1.8) 或[电脑版发布页](https://github.com/FrankAlden/OpenTV/releases/tag/v0.1.8) 的 **Assets** 中选安装包。GitHub 的 **Code / Download ZIP** 下载的是项目源代码。

<details>
<summary>如何核对下载文件？</summary>

手机版和电视版 APK 均已签名。电脑版安装包尚未进行 Windows 代码签名。打开下载目录，在 PowerShell 运行对应命令，把输出的 SHA-256 与上表中的校验值比对。若不一致，请勿运行。

```powershell
Get-FileHash .\OpenTV-Mobile-v0.1.8.apk -Algorithm SHA256
Get-FileHash .\OpenTV-TV-v0.1.8.apk -Algorithm SHA256
Get-FileHash .\OpenTV-v0.1.8-Windows-x64-Setup.exe -Algorithm SHA256
Get-FileHash .\OpenTV-v0.1.8-Windows-x64.zip -Algorithm SHA256
```

</details>

## Android 手机版

<p align="center">
  <a href="docs/assets/mobile-home.png"><img src="docs/assets/mobile-home.png" width="242" alt="手机版首页，竖屏选片和搜索"></a>
  &nbsp;&nbsp;
  <a href="docs/assets/mobile-live.png"><img src="docs/assets/mobile-live.png" width="242" alt="手机版直播，按分组或频道名查找"></a>
</p>

- **找片**　竖屏浏览片库，输入片名即可搜索多个影视源。结果陆续显示，搜到就能点开。
- **追剧**　选集后自动横屏播放。拖动进度条定位，双击画面左右两侧快退或快进 10 秒。下次从首页继续观看。
- **看直播**　按频道名搜索，长按收藏，双击画面两侧换台。线路失效时自动尝试备用线路。
- **管理片源**　在「我的」右上角进入设置，支持导入 TVBox JSON、M3U 或 TXT。搜索词可单独删除，清空搜索历史会保留收藏和观看进度。

[手机版源码与构建说明](tv/mobile/) · [手机安装指南](https://frankalden.github.io/OpenTV/#mobile-guide) · [备用下载页](https://opentv.wholebadger.chatgpt.site/#mobile-guide)

## Android TV 电视版

[![OpenTV 电视版首页，遥控器可直接选片、搜索或进入电视直播](docs/assets/tv.webp)](https://frankalden.github.io/OpenTV/#tv-guide)

**32 位和 64 位安卓电视共用一个 APK。** 适用于 Android 6.0 及以上、允许安装 APK 的 Android TV、Google TV、安卓智能电视和电视盒子。三星 Tizen、LG webOS、Apple tvOS 不能直接安装。

- **找影片**　用遥控器方向键移动，确认键选择。支持多源搜索、分类浏览、收藏和断点续播。清空搜索词会保留观看记录。
- **追剧**　按确认键暂停或继续，左右键快退或快进 10 秒，上下键打开选集和线路菜单。播完自动接下一集。
- **看直播**　上下键换台，左右键切线路，确认键打开菜单。线路失效或反复缓冲时自动尝试其他线路。长按频道可收藏。
- **换片源**　在「设置」中导入兼容的 TVBox JSON 或 M3U、TXT 直播列表。观看记录保存在电视本机，和电脑版分开。

[电视版源码、遥控器用法和构建说明](tv/) · [电视版安装指南](https://frankalden.github.io/OpenTV/#tv-guide)

## Windows 电脑版

[![OpenTV 电脑版首页，可从右侧继续观看，也可在下方浏览近期更新的影片](docs/assets/home.webp)](https://frankalden.github.io/OpenTV/#features)

- **找片**　输入电影、电视剧或动漫名称，按回车同时搜索多个影视源。同名结果会合并，点开就能选集、选线路。
- **追剧**　从首页右侧的「继续观看」接着上次的进度播放。在「收藏与历史」中管理观看记录，单独清空搜索历史不会影响续播。
- **看直播**　在「电视直播」右侧按频道分组换台。同一频道有多条线路时，OpenTV 会参考起播速度和缓冲情况自动选线，也可以手动切换。
- **换主题**　打开「设置」中的「通用」，选择深色或浅色模式。

| 分类浏览 | 电视直播 |
| --- | --- |
| [![按分类和类型筛选电影、电视剧或动漫](docs/assets/catalog.webp)](docs/assets/catalog.webp) | [![在直播播放器右侧选择频道和换台](docs/assets/live.webp)](docs/assets/live.webp) |

截图和演示使用示例片库。OpenTV 播放器免费，无需注册 OpenTV 账号。第三方片源决定可用内容和访问条件，请使用有权访问的内容。

### 电脑端片源与记录

**怎样添加片源？** 在「设置」的「配置源」中点击「选择文件…」导入本地 JSON，或填入订阅地址，添加并同步。支持 TVBox 标准 JSON 和 `tvbox-desktop/1` 格式。随包附有 `public-vod.json` 示例。直播可在配置的 `lives` 字段中引用 M3U 或 TXT 频道列表。

**片源没有响应怎么办？** 打开「影视源」测试站点，停用异常站点或更换配置。直播卡顿时，可以在当前频道切换可用线路。

**怎样升级或换电脑？** 退出程序，先备份旧程序目录里的 `data/`。将它复制到新的 `OpenTV.exe` 旁边再启动。若目标位置已有记录，请先另行备份。

<details>
<summary>从仓库构建 Windows 电脑版</summary>

本仓库保留了 OpenTV 的修改补丁、图标和构建脚本。准备 Node.js 20 或更新版本、npm、Git 和解压后的 [TVBox Desktop v0.1.0 便携包](https://github.com/hgtuj5688/tvbox-desktop/releases/tag/v0.1.0)。

```powershell
npm.cmd ci --ignore-scripts
node scripts/build-opentv.mjs "C:\path\to\TVBox Desktop"
```

v0.1.8 的构建输出位于 `dist/OpenTV-v0.1.8-Windows-x64/`。可以运行 `node scripts/test-windows-search.mjs dist/OpenTV-v0.1.8-Windows-x64` 离线验证搜索、分组和配置迁移。

三端使用同一份[默认影视源清单](tv/app/src/main/assets/default.json)和[片名别名表](tv/app/src/main/assets/search-aliases.json)。搜索会先提交原词，必要时用别名或片名的一部分补查，每个启用的站点最多请求三次。搜索词和补查词会发给这些站点。年份、类型明确的同名结果可合并选源，预告和解说单独显示。Windows 仅自动迁移内容与旧版内置文件完全相同的已启用预设，手动修改过的配置保持原样。

若要复现安装包，请将与源码版本匹配的原始便携版 ZIP 放入 `dist/`，使用 PowerShell 7 和 NSIS 3。在仓库根目录运行以下命令。脚本会先核对 ZIP 的 SHA-256，打包时不会读取本机的播放器目录或观看记录。

```powershell
./scripts/build-installer.ps1 -MakeNSIS "C:\path\to\NSIS\makensis.exe"
```

</details>

## 致谢与许可

OpenTV 电脑版基于 [hgtuj5688/tvbox-desktop](https://github.com/hgtuj5688/tvbox-desktop) v0.1.0。手机版和电视版使用 [AndroidX Media3](https://github.com/androidx/media) 播放。感谢各项目的作者和贡献者。OpenTV 源码采用 [MIT 许可证](LICENSE)，各依赖遵循其原许可证。
