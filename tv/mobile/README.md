# OpenTV 安卓手机版

[下载手机版 v0.1.3 APK](https://frankalden.github.io/OpenTV/downloads/OpenTV-Mobile-v0.1.3.apk) · [SHA-256 校验值](https://frankalden.github.io/OpenTV/downloads/OpenTV-Mobile-v0.1.3.apk.sha256) · [扫码安装](https://frankalden.github.io/OpenTV/#mobile-guide) · [电视版](../)

适用于 Android 6.0 及以上手机。应用 ID 为 `io.github.frankalden.opentv.mobile`。手机版、电视版各自保存配置、观看进度、搜索词和收藏，可以同时安装。

## 触屏操作

- 首页可搜索片名、切换影视源、继续上次观看。在「分类」中选择站点和分类，再点「全部年份」选择上映年份；切换年份后从第一页显示，恢复「全部年份」即可清除。片源分页时，页码表示源页；若本页没有标注该年份的影片，可继续翻页。未标明年份的影片仅在「全部年份」中显示。
- 点击影片查看详情，点简介可展开全文。点击剧集开始横屏播放，连续剧播完一集会自动播放下一集。
- 轻点画面显示或隐藏播放控件。拖动进度条定位，双击左右两侧快退或快进 10 秒，双击中间暂停或继续。
- 在直播页按频道分组筛选或搜索频道名，长按收藏。播放时双击左右两侧换台。打开「线路」可以手动切换，连接失败时会尝试备用线路。
- 「搜索 → 历史记录」可单条删除或清空搜索词，不影响观看记录。「我的」可查看收藏、移除观看进度。
- 在「我的」右上角进入设置。支持导入 TVBox JSON 订阅及 UTF-8 编码的 M3U、TXT 直播列表。仅导入直播列表时进入纯直播模式，可在设置中恢复公开配置。

与电视版共用[默认配置](../app/src/main/assets/default.json)。搜索词会发送到当前配置的站点。海报、节目和直播均由第三方提供，可能消耗移动流量。请使用可信配置和有权访问的内容。

## 应用内更新（从 0.1.2 开始）

冷启动会检查 [OpenTV 官方 Releases](https://github.com/FrankAlden/OpenTV/releases) 的手机版新版本。在「我的 → 设置 → 关于 OpenTV → 检查更新」也能手动检查。更新提示显示版本和更新说明；取消不会改变收藏、片源或观看进度。v0.1.2 之前的版本需从官网下载对应的正式包覆盖安装，无需卸载。

只有与已安装正式版同包名、同证书且版本号更高的官方 APK 才能覆盖升级。程序验证发行资产摘要和安装包后交给 Android 系统安装器，不能静默安装；若系统禁止安装，先确认是否确实信任发布方，再自行决定是否允许此应用安装更新。没有合格的直接更新资产时，请只从官方发布页核对，不要卸载旧版。测试包带独立的 `.debug` 后缀，不能用来原地更新正式包。

## 直播优化（v0.1.3）

频道列表分批显示。开台慢或播放中断时，播放器会抽查当前频道最多两条备用线路，优先尝试能读到媒体数据的线路。检测会产生少量额外流量。只有一条线路时，播放中断后会尝试重连一次。

播放器在本机记录各线路的起播耗时和近期卡顿情况，连续稳定播放约 20 秒才记为优选。短时间内反复卡顿会加快换线。直播画面可能略晚于实时信号，实际流畅度仍取决于频道来源和网络。

## 开发与验证

在 `tv` 目录使用 JDK 17、Android SDK Platform 35 和 Build Tools 34.0.0。设置 `ANDROID_HOME` 后运行以下命令。

```powershell
.\gradlew.bat :mobile:assembleDebug :mobile:assembleRelease :mobile:lintRelease :app:testReleaseUnitTest
```

调试包使用独立的 `.debug` 后缀。正式包生成于 `mobile/build/outputs/apk/release/`，安装前需用自己的发布密钥签名，后续更新必须保留该签名。

只连接专用测试模拟器时，可运行 `.\gradlew.bat :mobile:connectedDebugAndroidTest`。测试使用本地 HTTP 示例片库和短片，会替换并清理调试包的数据。
