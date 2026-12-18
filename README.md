<p align="center"><img src="assets/brand/placelog.svg" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog

**The places you visit tell your story.** See your day on a map, rediscover a trip through your photos, and plan where to go next. Placelog brings your visits and activities together in one timeline.

[App Store · Previous release](https://apps.apple.com/app/id6761982162) · [Privacy](privacy.html) · [Support](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Record your day">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Plan a trip, day by day">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="See your patterns">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Features

- **Record your day**  Log visits automatically or add them yourself. Follow your day on a timeline and a map. Tag a visit as work, a meal, or a commute, or create your own activities.

- **Rediscover past moments**  Link photos to visits or use them to fill in gaps in your history. Find the places and cities you visited and the memories that go with them.

- **Plan a trip, day by day**  Browse trips that Placelog groups for you, add a past journey, or plan your next one. Organize stops by day and see the full itinerary on a map.

- **See your patterns**  Compare daily distances, see where you spend time, and create a card to share a favorite experience. Check your progress on Apple Watch or the Lock Screen.

## Privacy

You choose what to record and what to share. Manage location recording and optional iCloud sync in Settings.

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
