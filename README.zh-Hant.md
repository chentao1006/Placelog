<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# 地方客 – 自動記錄生活足跡

**還記得上次旅行時，湖邊那間咖啡店在哪裡嗎？** 翻到一張相片，就能找回當時去過的店，看看那天還走了哪些地方，再把喜歡的景點排進下次行程。

[地方客](https://placelog.ct106.com/?lang=zh-Hant) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [隱私權政策](privacy.html) · [聯絡支援](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store-zh-tw.svg" height="40" alt="從 App Store 下載"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play-zh-tw.png" height="40" alt="Google Play 立即下載"></a>
</p>

<p align="center">
  <img src="assets/app-store/zh-Hans/iPhone/01-自动记录足迹.png" width="31%" alt="沿著時間軸回顧一天">
  <img src="assets/app-store/zh-Hans/iPhone/04-看清下一站.png" width="31%" alt="逐日安排行程">
  <img src="assets/app-store/zh-Hans/iPhone/03-时间都去哪了.png" width="31%" alt="看看時間花在哪裡">
</p>

[▶ Placelog · iPhone](assets/app-store/zh-Hans/video/iPhone.mp4) · [iPad](assets/app-store/zh-Hans/video/iPad.mp4) · [Duo](assets/app-store/zh-Hans/video/Duo.mp4)

## 功能

- **沿著時間軸回顧一天**  開啟定位記錄後，地方客會自動記下你去過的地方和停留時間。選個日期，對照地圖上的路線，從早到晚重溫每一站。

- **從相片找回地點**  點開一筆造訪記錄，就能看到當時拍的相片。開始記錄之前的旅程，也能用帶有位置資訊的相片補上足跡。

- **逐日安排行程**  按年份瀏覽過去的旅程。規劃下次旅行時，為每天選擇城市、調整景點順序，在地圖上確認怎麼走最順路。

- **看看時間花在哪裡**  比較通勤、運動和休閒的時間，查看每天的移動距離。出門在外，也能從鎖定畫面或 Apple Watch 掌握行程進度。

## 隱私權政策

足跡儲存在裝置上。你可以隨時暫停記錄，也能自行選擇是否透過 iCloud 同步。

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
