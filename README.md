<p align="center">
  <img src="assets/1024x1024bb.png" width="96" alt="地方客应用图标">
</p>

# 地方客 · Placelog

地方客把你去过的地方、停留的时间和途中使用的交通方式串成一条时间线。点开某一天，就能在地图上回看路线，找到沿途拍过的照片，或给一次值得记住的停留补上几句话。

[查看已发布的地方客旧版](https://apps.apple.com/cn/app/id6761982162) · [隐私政策](privacy.html) · [旧版迁移指南](ios/MIGRATION.md)

<p align="center">
  <img src="marketing/app-store/zh-Hans/iPhone/01-自动记录足迹.png" width="31%" alt="在地图和时间线上查看一天的足迹">
  <img src="marketing/app-store/zh-Hans/iPhone/05-按天安排行程.png" width="31%" alt="按天安排城市与行程">
  <img src="marketing/app-store/zh-Hans/iPhone/03-时间都去哪了.png" width="31%" alt="按活动回顾时间分配">
</p>

## 记录一天，规划一趟旅行

- **足迹**　开启定位记录后，地方客会识别停留地点和交通路段。你可以修正到离时间、调整交通方式，也可以把相邻记录合成一次活动。
- **出行**　出发前，按天安排城市、地点和路线。开启 AI 辅助后，可以提出“少走路，下午留两个小时逛博物馆”这样的要求，查看建议后再决定是否应用。
- **回顾**　选择一段时间，看看自己在哪些地方停留最久、最常使用哪种交通方式。也可以从带有位置的照片补录以前的足迹，生成分享卡片或路线视频。
- **随时查看**　通过锁屏实时活动、桌面小组件和 Apple Watch 查看当前状态与行程进度。

## 语言与数据

在 **设置 → 语言** 中查看当前语言，点按后前往 iOS 系统设置修改。简体中文和繁体中文显示为「地方客」，英语、日语、韩语、法语、德语、西班牙语和葡萄牙语显示为 Placelog。新的 AI 请求会使用当前 App 语言，已有对话保留原文。

足迹和行程保存在本机。你可以选择开启 iCloud 同步，在 **设置 → 数据备份与清理** 中导出备份，或单独管理原始 GPS 轨迹。使用在线 AI 功能时，请留意所选服务和发送给它的记录内容。

### 从旧版迁移

本仓库的 iOS 应用使用新的 Bundle ID `com.ct106.placelog`。上方 App Store 链接指向原有的 `com.ct106.difangke`。

**两版在同一设备上共用足迹、地点和行程数据库。在任一版本中删除这些记录，另一版也会受到影响。** 迁移前请保留旧版，暂停旧版记录，避免两版同时采集轨迹。

1. 将旧版更新到带有「准备迁移到新版」入口的版本。在 **设置 → 数据备份与清理** 中点按该入口。
2. 在同一设备上打开新版，进入 **设置 → 数据备份与清理 → 从旧版导入数据**，导入原始轨迹、路线、AI 对话和部分偏好设置。
3. 重新打开新版，核对数据并检查定位、通知、照片、健康和 iCloud 设置。自定义 AI 服务的密钥需要重新填写。

如果旧版还没有迁移入口，请先保留旧版及其数据。普通 JSON 备份只覆盖部分记录，无法替代上述迁移。

## iOS 本地开发

主应用最低支持 iOS 17.6，手表应用最低支持 watchOS 10.0。使用 Xcode 打开 [Placelog.xcodeproj](ios/Placelog.xcodeproj)，选择 `Placelog` 方案。

从仓库根目录运行以下命令，在缺少本地配置时创建空字典，然后打开项目。

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

- **服务配置**　[Config.plist](ios/Placelog/Config.plist) 提供默认配置，`Secrets.plist` 中的同名字段会覆盖默认值。空字典仅满足工程资源引用，依赖凭据的服务仍需单独配置。请勿提交本地密钥。
- **签名与存储**　检查主应用、Widget 和 Watch 各目标的签名与权限。要访问旧版数据，需使用同一开发团队并关联原有的 App Group 和 iCloud 容器。具体标识、归档参数和真机验收步骤见[迁移指南](ios/MIGRATION.md)。
- **本地化**　界面文案在各语言目录的 `Localizable.strings` 中，应用名称与权限说明在 `InfoPlist.strings` 中。添加动态文案时，请为整句设置翻译并核对各语言的占位符。

足迹库 `dfk_v5_stable.store` 与行程库 `dfk_trip_v1.store` 使用独立的 SwiftData 容器，通过 UUID 关联记录。修改数据模型前请先阅读[项目规则](AGENTS.md)中的数据库兼容性要求。
