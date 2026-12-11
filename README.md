# OpenTV

<img src="assets/opentv.png" alt="OpenTV" width="72">

OpenTV 是基于 TVBox Desktop v0.1.0 的 Windows 影视聚合与直播客户端。可以跨片源搜索电影、剧集和动漫，按分类浏览，从观看记录接着看。

- **电视直播**根据本机的起播速度和缓冲情况选择线路，起播超时或连续缓冲时尝试备用线路。
- **搜索历史**可以单条删除或清空，观看记录在「收藏与历史」中单独管理。
- **显示模式**可在「设置 → 通用」切换深浅色。

## 使用

从 [Releases](../../releases) 下载 Windows x64 便携包，解压后运行 `OpenTV.exe`。可在「设置」中导入本地配置文件或订阅地址。配置和使用记录保存在程序目录的 `data/` 中。 便携包内附 `public-vod.json`，可从「设置 → 配置源」导入。

## 复现构建

本仓库保存 OpenTV 的修改补丁、图标和构建脚本。需要 Node.js 20 或更新版本、npm 和 Git，以及解压后的 [TVBox Desktop v0.1.0 官方便携包](https://github.com/hgtuj5688/tvbox-desktop/releases/tag/v0.1.0)。

```powershell
npm.cmd ci --ignore-scripts
node scripts/build-opentv.mjs "C:\path\to\TVBox Desktop"
```

输出位于 `dist/OpenTV-Windows-x64/`。

## 许可证

本项目沿用 MIT 许可证。上游代码与原版应用来自 [hgtuj5688/tvbox-desktop](https://github.com/hgtuj5688/tvbox-desktop)，版权声明见 [LICENSE](LICENSE)。
