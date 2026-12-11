# OpenTV

<img src="assets/opentv.png" alt="OpenTV" width="72">

OpenTV 是基于 TVBox Desktop v0.1.0 的 Windows 影视聚合与直播客户端。可以跨片源搜索电影、剧集和动漫，按分类浏览，从观看记录接着看。

- **首页**展示近期更新的影片和继续观看入口。
- **分类浏览**可通过左侧分类栏和子分类筛选影片。
- **电视直播**在播放器右侧显示频道列表，根据本机的起播速度和缓冲情况选择线路。
- **搜索历史**可以单条删除或清空，观看记录在「收藏与历史」中单独管理。
- **显示模式**可在「设置 → 通用」切换深浅色。

## 使用

下载 `OpenTV-v0.1.1-Windows-x64.zip`，解压后运行 `OpenTV.exe`。 [下载 OpenTV](https://github.com/FrankAlden/OpenTV/releases/latest)

可在「设置 → 配置源」中导入本地配置文件或订阅地址，便携包里附有 `public-vod.json`。如果从旧版升级，将旧版程序目录里的 `data/` 复制到新版目录即可带上原有配置和记录。

## 复现构建

本仓库保存 OpenTV 的修改补丁、图标和构建脚本。需要 Node.js 20 或更新版本、npm 和 Git，以及解压后的 [TVBox Desktop v0.1.0 官方便携包](https://github.com/hgtuj5688/tvbox-desktop/releases/tag/v0.1.0)。

```powershell
npm.cmd ci --ignore-scripts
node scripts/build-opentv.mjs "C:\path\to\TVBox Desktop"
```

输出位于 `dist/OpenTV-v0.1.1-Windows-x64/`。

## 许可证

本项目沿用 MIT 许可证。上游代码与原版应用来自 [hgtuj5688/tvbox-desktop](https://github.com/hgtuj5688/tvbox-desktop)，版权声明见 [LICENSE](LICENSE)。
