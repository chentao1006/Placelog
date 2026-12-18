<p align="center"><img src="assets/brand/placelog.svg" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# 地方客

**走過的地方，藏著你的日常。** 用時間軸串起每天的足跡，在地圖上重溫旅程，透過照片找回當時的回憶，再逐日規劃下一次出發。

[App Store · 舊版下載](https://apps.apple.com/app/id6761982162) · [隱私權政策](privacy.html) · [聯絡支援](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <img src="assets/app-store/zh-Hans/iPhone/01-自动记录足迹.png" width="31%" alt="記錄每天的足跡">
  <img src="assets/app-store/zh-Hans/iPhone/04-看清下一站.png" width="31%" alt="整理與規劃旅程">
  <img src="assets/app-store/zh-Hans/iPhone/03-时间都去哪了.png" width="31%" alt="看看時間花在哪裡">
</p>

[▶ Placelog · iPhone](assets/app-store/zh-Hans/video/iPhone.mp4) · [iPad](assets/app-store/zh-Hans/video/iPad.mp4) · [Duo](assets/app-store/zh-Hans/video/Duo.mp4)

## 功能

- **記錄每天的足跡**  自動記錄到訪的地點，也能手動補上。對照地圖和時間軸回顧一天，標記工作、用餐、通勤，或自訂活動類型。

- **找回過去的時光**  將照片連結到足跡，也能用照片補上過去的紀錄。重訪去過的城市和地點，找回當時的回憶。

- **整理與規劃旅程**  查看自動整理的旅程，補記過去的旅行，或逐日安排下一趟旅程的停靠點，在地圖上查看完整路線。

- **看看時間花在哪裡**  比較每日里程，看看自己最常停留的地方。製作分享卡片，或在 Apple Watch 和鎖定畫面查看行程進度。

## 隱私權政策

由你決定要記錄和分享什麼。可在設定中管理定位紀錄與 iCloud 同步。

## 從舊版移轉

`com.ct106.difangke` → `com.ct106.placelog`

保留舊版並暫停記錄。兩版在同一部裝置共用資料庫，在任一版本刪除足跡、地點或行程都會影響另一版。在「設定 → 資料備份與清理」中，先在舊版準備移轉，再於新版匯入。核對資料和權限，重新輸入自訂 AI 金鑰。若沒有移轉選項，請保留舊版，單靠 JSON 備份無法還原全部資料。

## iOS 本機開發

iOS 17.6+ · watchOS 10.0+ · [Xcode](ios/Placelog.xcodeproj) · [SwiftData](ios/MIGRATION.md) · [Config.plist](ios/Placelog/Config.plist) · [AGENTS.md](AGENTS.md)

用 Xcode 開啟專案，選擇 Placelog 方案並設定簽署團隊。請勿提交金鑰。變更簽署或儲存設定前請先閱讀移轉指南。

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

SwiftData · `dfk_v5_stable.store` + `dfk_trip_v1.store` · [ModelContainer](ios/MIGRATION.md)
