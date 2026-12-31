<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog – Carnet de voyage

**Où était ce petit café au bord du lac ?** Une photo suffit pour retrouver le café de vos vacances. Revoyez le parcours de cette journée et ajoutez une étape à votre prochain séjour.

[Placelog](https://placelog.ct106.com/?lang=fr) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [Confidentialité](privacy.html) · [Assistance](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store-fr-fr.svg" height="40" alt="Télécharger dans l’App Store"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play-fr-fr.png" height="40" alt="Disponible sur Google Play"></a>
</p>

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Votre journée sur la carte">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Un itinéraire jour par jour">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="Du temps pour chaque activité">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Fonctions

- **Votre journée sur la carte**  Activez l’enregistrement de votre position pour que Placelog note automatiquement vos arrêts et leur durée. Choisissez une date pour suivre votre itinéraire dans l’ordre de vos visites.

- **Vos souvenirs en photos**  Ouvrez une visite pour voir les photos prises sur place. Les photos géolocalisées permettent aussi de compléter votre historique avec des voyages plus anciens.

- **Un itinéraire jour par jour**  Retrouvez vos voyages classés par année. Pour le prochain, choisissez les villes et les étapes de chaque journée, puis ajustez leur ordre en consultant la carte.

- **Du temps pour chaque activité**  Comparez les distances parcourues chaque jour et le temps consacré aux trajets ou au sport. Suivez votre progression sur l’écran verrouillé ou sur votre Apple Watch.

## Confidentialité

Vos données sont enregistrées sur votre appareil. Vous pouvez suspendre l’enregistrement à tout moment et choisir de synchroniser vos visites avec iCloud.

## Passer à la nouvelle app

`com.ct106.difangke` → `com.ct106.placelog`

Gardez l’ancienne app et suspendez l’enregistrement. Les deux apps partagent les bases de données sur le même appareil. Supprimer une visite, un lieu ou un voyage affecte les deux. Dans les réglages de sauvegarde, préparez le transfert dans l’ancienne app puis importez dans la nouvelle. Vérifiez les données et autorisations et saisissez à nouveau votre clé IA. Si l’option manque, conservez l’ancienne app. Le fichier JSON seul est incomplet.

## Développement iOS

iOS 17.6+ · watchOS 10.0+ · [Xcode](ios/Placelog.xcodeproj) · [SwiftData](ios/MIGRATION.md) · [Config.plist](ios/Placelog/Config.plist) · [AGENTS.md](AGENTS.md)

Ouvrez le projet dans Xcode et choisissez le schéma Placelog et votre équipe de signature. Gardez vos clés hors de Git. Consultez le guide de migration avant de modifier la signature ou le stockage.

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

SwiftData · `dfk_v5_stable.store` + `dfk_trip_v1.store` · [ModelContainer](ios/MIGRATION.md)
