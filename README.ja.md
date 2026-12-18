<p align="center"><img src="assets/brand/placelog.svg" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog

**歩いた道から、一日がよみがえる。** 訪れた場所とそこでの活動をタイムラインに。地図と写真で旅を振り返り、次の旅行は一日ずつ計画できます。

[App Store · 旧版](https://apps.apple.com/app/id6761982162) · [プライバシー](privacy.html) · [サポート](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="一日の足取りを記録">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="一日ずつ旅を計画">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="暮らしのリズムを知る">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## 機能

- **一日の足取りを記録**  訪れた場所を自動で記録し、手動でも追加できます。地図とタイムラインを見ながら、仕事や食事、通勤などの活動を設定。自分だけの分類も作れます。

- **写真から思い出を探す**  写真を訪問記録に結び付けたり、写真から過去の記録を補ったりできます。訪れた街や場所から、あの日の思い出をたどれます。

- **一日ずつ旅を計画**  自動でまとめられた旅を振り返り、過去の旅行を追加。次の旅行は日ごとに訪問先を並べて、ルート全体を地図で確認できます。

- **暮らしのリズムを知る**  毎日の移動距離や滞在時間を比較し、思い出をカードにして共有。Apple Watch やロック画面でも旅の進み具合を確認できます。

## プライバシー

何を記録し、何を共有するかは自分で選べます。位置情報の記録と iCloud 同期は設定で管理できます。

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
