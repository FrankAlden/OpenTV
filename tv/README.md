# OpenTV 电视版

使用安卓手机触屏操作，请前往[手机版](mobile/)。本页介绍电视和电视盒子的遥控器版本。

用电视遥控器找电影、选集追剧、看直播。**32 位和 64 位安卓电视共用同一个 APK**，不用先查处理器型号。适用于运行 Android 6.0 或更新系统、允许安装 APK 的 Android TV、Google TV 和安卓电视盒子。

[直接下载 v0.1.8 APK](https://github.com/FrankAlden/OpenTV/releases/download/tv-v0.1.8/OpenTV-TV-v0.1.8.apk) · [校验值](https://github.com/FrankAlden/OpenTV/releases/download/tv-v0.1.8/OpenTV-TV-v0.1.8.apk.sha256) · [版本说明](https://github.com/FrankAlden/OpenTV/releases/tag/tv-v0.1.8) · [官网安装指南](https://frankalden.github.io/OpenTV/#tv-guide)

在电视浏览器中下载 APK，或用电脑将 APK 复制到 U 盘，插到电视上，用文件管理器打开并按系统提示安装。安装后在应用列表中打开 **OpenTV**。不适用于三星 Tizen、LG webOS、Apple tvOS 或禁止安装第三方 APK 的机型。

使用 v0.1.2 或更高正式版时，可用遥控器进入「设置 → 检查更新 → 下载并更新」。更早的版本请下载电视版 APK 覆盖安装，无需卸载。

## 遥控器操作

| 场景 | 怎么用 |
| --- | --- |
| 浏览 | 按方向键移动高亮框，确认键打开。返回键先回到顶部导航，再回到首页或退出。 |
| 看电影、电视剧 | 按确认键暂停或继续，左右键快退或快进 10 秒，上下键打开选集和线路菜单。支持自动下一集。 |
| 看直播 | 上下键在当前分组换台，左右键换线路，确认键打开菜单。线路失效或反复缓冲时会尝试备用线路。 |
| 收藏 | 在影片详情页选择收藏，或在频道列表长按确认键。「我的」中可查看收藏和观看进度。 |
| 搜索 | 输入片名搜索多个站点。在历史词条上长按确认键删除单条，选择「清空搜索历史」保留观看进度和收藏。 |

## 片源与隐私

- 内附[公开配置](app/src/main/assets/default.json)，直播列表来自 [Guovin/iptv-api](https://github.com/Guovin/iptv-api)、[IPTV-org](https://github.com/iptv-org/iptv) 和公开 TXT 列表。内容、可用性和访问条件由第三方决定。请只使用有权访问的内容。
- 在「设置」中输入订阅地址并选择「导入或更新」，或通过「选择文件」导入本地文件。部分电视系统缺少文件选择器，可改用地址。导入新配置会替换当前配置，选择「恢复公开配置」可切回默认源。
- 兼容 TVBox JSON 中的苹果 CMS JSON 接口（`sites[].api`）与直播列表（`lives[].url`）。单独导入 M3U 或 TXT 列表会进入纯直播模式。支持 UTF-8、最大 4 MiB、HTTP(S) 播放地址，不执行第三方脚本和插件。
- 播放器使用 AndroidX Media3，支持 HLS、DASH、MP4。具体编解码能力取决于设备。不解析需要额外登录、插件或 DRM 授权的网页。
- 收藏、历史和设置保存在电视本机，不与电脑版同步。卸载或清除应用数据将移除本机记录。搜索词会发往选用的站点，加载片库、海报、播放列表和视频时会访问相应服务器。优先使用可信的 HTTPS 地址。

## 直播换线改进（v0.1.5）

同一频道的不同名称会归到一起，例如 CCTV-17 HD 和 CCTV17。CCTV5 与 CCTV5+ 仍分开显示。遇到直播源拒绝访问时，播放器会尝试备用线路，优先考虑不同服务器，并兼容部分没有 .m3u8 后缀的直播地址。

## 直播优化（v0.1.3）

频道列表分批显示。开台慢或播放中断时，播放器会抽查当前频道最多两条备用线路，优先尝试能读到媒体数据的线路。检测会产生少量额外流量。只有一条线路时，播放中断后会尝试重连一次。

播放器在本机记录各线路的起播耗时和近期卡顿情况，连续稳定播放约 20 秒才记为优选。短时间内反复卡顿会加快换线。直播画面可能略晚于实时信号，实际流畅度仍取决于频道来源和网络。

## 本地构建和测试

v0.1.8 新增片名纠错。试试搜「阿妈的情书」。如果片源收录了《给阿嬷的情书》，即使把「嬷」写成了「妈」，也有机会找到它。 至少包含四个汉字的中文片名支持部分单字纠错，优先匹配原词。

OpenTV 会合并标有不同清晰度、配音或已知别名的同一作品，保留不同年份、不同季和上下部。打开「设置」可查看当前应用以 32 位还是 64 位运行。搜索会按需向每个站点发出最多三次请求。标有多个源的海报可以直接按确认键进入详情，长按确认键可选择其他源。使用自定义配置时仍只搜索该配置内的站点。

准备 JDK 17、Android SDK Platform 35、Build Tools 34.0.0，设置 `ANDROID_HOME` 或在本目录的 `local.properties` 指定 `sdk.dir`。在本目录运行以下命令。macOS 或 Linux 下使用 `./gradlew`。

```powershell
.\gradlew.bat :app:testReleaseUnitTest :app:lintRelease :app:assembleDebug :app:assembleRelease
```

调试包在 `app/build/outputs/apk/debug/`，应用 ID 以 `.debug` 结尾。正式包在 `app/build/outputs/apk/release/`，需使用自己的密钥签名。自签包不能覆盖官网版本。

构建电视版时会检查每个构建类型只生成一个通用 APK。当前播放器使用系统解码器，APK 没有按处理器架构区分的原生库。如果以后加入原生库，构建会检查是否同时包含 32 位 ARM（`armeabi-v7a`）和 64 位 ARM（`arm64-v8a`）的对应文件。

在独立的 Android TV 模拟器中运行 `.\gradlew.bat :app:connectedDebugAndroidTest`，可验证播放、续播、遥控器换台、故障切换、海报列表和历史记录。测试使用调试包、本机 HTTP 服务与示例素材，并清理调试包的测试记录。

电视版使用 [AndroidX Media3](https://github.com/androidx/media) 播放。遥控器交互参考了 [Android TV 示例](https://github.com/android/tv-samples)、[Jellyfin Android TV](https://github.com/jellyfin/jellyfin-androidtv) 和 [TVBox](https://github.com/ZxxXinI/tvbox)。OpenTV 源码按仓库的 [MIT 许可证](../LICENSE) 提供，各依赖遵循其原许可证。

## 点播弹幕（v0.1.4）

按遥控器上键或下键打开播放菜单，选择「弹幕」后开启。弹幕默认关闭，与其他平台同片、同年份、同集的观众共享。可调整透明度、时间，撤回本机在本集的上一条，或举报并隐藏。不要发送个人信息。
