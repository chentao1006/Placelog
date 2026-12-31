<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# 地方客 – 自动记录生活足迹

**去年旅行时，那家临湖的咖啡馆在哪儿？** 地方客帮你记录去过哪里、在那里做了什么，也帮你找回值得记住的日子。从每天的足迹，到一段旅程，再到长期的出行节奏，让生活留下清晰的线索。去年旅行时，那家临湖的咖啡馆在哪儿？

[地方客](https://placelog.ct106.com/?lang=zh-Hans) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [隐私政策](privacy.html) · [联系支持](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store-zh-cn.svg" height="40" alt="从 App Store 下载"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play-zh-cn.png" height="40" alt="去 Google Play 商店下载"></a>
</p>

<p align="center">
  <img src="assets/app-store/zh-Hans/iPhone/01-自动记录足迹.png" width="31%" alt="回看一天怎么走过">
  <img src="assets/app-store/zh-Hans/iPhone/04-看清下一站.png" width="31%" alt="把想去的地方排进每一天">
  <img src="assets/app-store/zh-Hans/iPhone/03-时间都去哪了.png" width="31%" alt="看看时间花在哪儿">
</p>

[▶ Placelog · iPhone](assets/app-store/zh-Hans/video/iPhone.mp4) · [iPad](assets/app-store/zh-Hans/video/iPad.mp4) · [Duo](assets/app-store/zh-Hans/video/Duo.mp4)

## 功能

- **回看一天怎么走过**  开启定位记录后，地方客会自动记下到过的地方和停留时长。选一天，沿着地图上的路线，就能从早到晚回看每一站。

- **从照片找到地点**  点开一次停留，看看当时拍的照片。开始记录之前的旅行，也可以用带位置信息的照片补回足迹。

- **把想去的地方排进每一天**  按年份翻看过去的旅程。计划下一次出发时，逐日选择城市、调整地点顺序，在地图上看看怎么走更顺路。

- **看看时间花在哪儿**  对比通勤、运动和休闲各用了多少时间，看看每天走了多远。出行时，在锁屏或 Apple Watch 上就能查看进度。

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
