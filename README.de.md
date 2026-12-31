<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog – Mein Reisetagebuch

**Wo war noch mal das kleine Café am See?** Ein Foto hilft dir, das Café vom letzten Urlaub wiederzufinden. Auf der Karte siehst du, wo du an dem Tag noch warst, und kannst den nächsten Besuch planen.

[Placelog](https://placelog.ct106.com/?lang=de) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [Datenschutz](privacy.html) · [Support](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store-de-de.svg" height="40" alt="Im App Store laden"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play-de-de.png" height="40" alt="Jetzt bei Google Play"></a>
</p>

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Dein Tag auf der Karte">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Die nächste Reise planen">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="Wofür nimmst du dir Zeit?">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Funktionen

- **Dein Tag auf der Karte**  Wenn du die Standortaufzeichnung aktivierst, hält Placelog automatisch fest, wo du warst und wie lange du geblieben bist. Wähle ein Datum und folge deiner Route von Station zu Station.

- **Erinnerungen in Fotos**  Tippe auf einen Besuch, um die Fotos von dort anzusehen. Mit Fotos, die Standortdaten enthalten, kannst du auch frühere Reisen in deiner Zeitleiste ergänzen.

- **Die nächste Reise planen**  Blättere nach Jahren durch vergangene Reisen. Wähle für jeden Reisetag Städte und Ziele aus und lege auf der Karte fest, in welcher Reihenfolge du sie besuchst.

- **Wofür nimmst du dir Zeit?**  Vergleiche deine täglichen Strecken und die Zeit, die du beim Pendeln oder beim Sport verbringst. Unterwegs siehst du deinen Fortschritt auf dem Sperrbildschirm oder der Apple Watch.

## Datenschutz

Deine Aufzeichnungen bleiben auf deinem Gerät. Du kannst die Aufnahme jederzeit pausieren und die Synchronisierung über iCloud auf Wunsch aktivieren.

## Wechsel von der alten App

`com.ct106.difangke` → `com.ct106.placelog`

Behalte die alte App und pausiere die Aufzeichnung. Beide Apps nutzen auf demselben Gerät gemeinsame Datenbanken. Löschungen von Besuchen, Orten und Reisen gelten für beide. Bereite in den Backup-Einstellungen der alten App den Umzug vor und importiere die Daten in der neuen App. Prüfe Daten und Berechtigungen und gib eigene KI-Schlüssel erneut ein. Fehlt die Option, behalte die alte App. JSON allein sichert nicht alle Daten.

## Für iOS entwickeln

iOS 17.6+ · watchOS 10.0+ · [Xcode](ios/Placelog.xcodeproj) · [SwiftData](ios/MIGRATION.md) · [Config.plist](ios/Placelog/Config.plist) · [AGENTS.md](AGENTS.md)

Öffne das Projekt in Xcode und wähle das Schema Placelog und dein Signierungsteam. Halte Schlüssel aus Git heraus. Lies vor Änderungen an Signierung oder Speicher den Migrationsleitfaden.

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

SwiftData · `dfk_v5_stable.store` + `dfk_trip_v1.store` · [ModelContainer](ios/MIGRATION.md)
