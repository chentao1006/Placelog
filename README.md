<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog – Location Journal

**Remember the café, not the address.** Find a café from last summer through a photo, see how long you stayed and add it to your next trip. Placelog keeps your visits and routes together on one map.

[Placelog](https://placelog.ct106.com/?lang=en) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [Privacy](privacy.html) · [Support](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store.png" height="40" alt="Download on the App Store"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play.png" height="40" alt="Get it on Google Play"></a>
</p>

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Follow your day">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Plan the next trip">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="See where your time goes">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Features

- **Follow your day**  With location recording on, Placelog logs where you stop and how long you stay. Open a date to see your stops in order and trace the route between them.

- **Find a place through a photo**  Open a visit to see the photos you took there. Photos with location data can also fill gaps in your timeline from before you started recording.

- **Plan the next trip**  Look back through past trips by year. For your next one, choose cities for each day, arrange your stops and check the route on the map.

- **See where your time goes**  Compare time spent on different activities and distances traveled each day. Check your progress on the Lock Screen or Apple Watch.

## Privacy

You can pause recording at any time. Your journal is stored on your device. You can turn on iCloud sync in Settings.

## Upgrading from the original app

`com.ct106.difangke` → `com.ct106.placelog`

Keep the original app installed and pause recording. Both apps share the same databases on this device. Deleting a visit, place, or trip in either app affects both. In Settings → Data backup and cleanup, prepare the transfer in the old app, then import it in the new one. Verify your data and permissions and reenter any custom AI key. If the transfer option is missing, keep the original app. A JSON backup alone is incomplete.

## Build for iOS

iOS 17.6+ · watchOS 10.0+ · [Xcode](ios/Placelog.xcodeproj) · [SwiftData](ios/MIGRATION.md) · [Config.plist](ios/Placelog/Config.plist) · [AGENTS.md](AGENTS.md)

Open the project in Xcode and select the Placelog scheme. Use your own signing team and keep credentials out of Git. See the migration guide before changing storage or signing.

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

SwiftData · `dfk_v5_stable.store` + `dfk_trip_v1.store` · [ModelContainer](ios/MIGRATION.md)
