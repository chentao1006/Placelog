<p align="center"><img src="assets/brand/placelog.svg" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog

**Jeder Ort erzählt von deinem Tag.** Sieh deinen Tag auf der Karte, finde Reisen anhand deiner Fotos wieder und plane die nächste Etappe. Placelog verbindet Orte und Aktivitäten in einer Zeitleiste.

[App Store · Alte Version](https://apps.apple.com/app/id6761982162) · [Datenschutz](privacy.html) · [Support](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Dein Tag auf der Karte">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Reisen Tag für Tag planen">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="Dein Alltag in Zahlen">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Funktionen

- **Dein Tag auf der Karte**  Lass Besuche automatisch erfassen oder trage sie selbst ein. Ordne ihnen Arbeit, Essen oder Pendeln zu und erstelle eigene Aktivitäten. Karte und Zeitleiste zeigen deinen Tagesablauf.

- **Momente wiederfinden**  Verknüpfe Fotos mit Besuchen oder ergänze frühere Einträge anhand deiner Bilder. Über Orte und Städte findest du besondere Momente wieder.

- **Reisen Tag für Tag planen**  Blättere durch automatisch zusammengestellte Reisen, trage frühere Ausflüge nach oder plane neue. Lege für jeden Tag Stationen fest und sieh dir die ganze Route auf der Karte an.

- **Dein Alltag in Zahlen**  Vergleiche tägliche Strecken und Aufenthaltszeiten. Teile Erinnerungen als Karte und verfolge deine Reise auf der Apple Watch oder dem Sperrbildschirm.

## Datenschutz

Du entscheidest, was du festhältst und teilst. Standortaufzeichnung und iCloud-Synchronisierung lassen sich in den Einstellungen verwalten.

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
