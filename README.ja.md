<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog – おでかけ記録

**あの旅で立ち寄ったカフェ、どこだっけ？** 写真を手がかりに、もう一度行きたいお店を探してみませんか。立ち寄った場所や移動ルートを地図で振り返り、次の旅の予定に加えられます。

[Placelog](https://placelog.ct106.com/?lang=ja) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [プライバシー](privacy.html) · [サポート](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store-ja-jp.svg" height="40" alt="App Storeからダウンロード"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play-ja-jp.png" height="40" alt="Google Playで手に入れよう"></a>
</p>

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="一日の足取りをたどる">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="旅の予定を一日ずつ立てる">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="時間の使い方を見直す">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## 機能

- **一日の足取りをたどる**  位置情報の記録をオンにすると、訪れた場所と滞在時間が自動で残ります。日付を選ぶと、その日の行き先をタイムラインと地図で確認できます。

- **写真から思い出を探す**  訪問先をタップすると、そこで撮った写真が並びます。位置情報付きの写真があれば、記録を始める前の旅も振り返れます。

- **旅の予定を一日ずつ立てる**  これまでの旅は年ごとに一覧で表示。次の旅は、日ごとに都市と立ち寄り先を選び、地図を見ながら回る順番を決められます。

- **時間の使い方を見直す**  通勤や運動にかけた時間、一日ごとの移動距離を比較できます。旅行中はロック画面や Apple Watch でも進み具合を確認できます。

## プライバシー

記録は端末に保存され、いつでも一時停止できます。iCloud 同期は任意です。

## 旧版からの移行

`com.ct106.difangke` → `com.ct106.placelog`

旧版を残したまま記録を停止してください。同じ端末ではデータベースを共有するため、訪問記録、場所、旅行を削除すると両方に反映されます。設定のバックアップ画面で旧版の移行準備を行い、新版で読み込みます。データと権限を確認し、独自の AI キーを再入力します。移行項目がなければ旧版を残してください。JSON だけでは全データを復元できません。

## iOS のビルド

iOS 17.6+ · watchOS 10.0+ · [Xcode](ios/Placelog.xcodeproj) · [SwiftData](ios/MIGRATION.md) · [Config.plist](ios/Placelog/Config.plist) · [AGENTS.md](AGENTS.md)

Xcode でプロジェクトを開き、Placelog スキームと署名チームを選択してください。秘密鍵はコミットせず、署名や保存先を変える前に移行ガイドをご覧ください。

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

SwiftData · `dfk_v5_stable.store` + `dfk_trip_v1.store` · [ModelContainer](ios/MIGRATION.md)
