<p align="center"><img src="assets/brand/placelog.svg" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog

**Chaque lieu raconte un peu de votre vie.** Retrouvez votre journée sur une carte, revivez un voyage en photos et préparez le suivant. Placelog réunit vos visites et vos activités sur un même fil.

[App Store · Ancienne version](https://apps.apple.com/app/id6761982162) · [Confidentialité](privacy.html) · [Assistance](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Votre journée sur la carte">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Un voyage, jour après jour">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="Votre rythme au quotidien">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Fonctions

- **Votre journée sur la carte**  Enregistrez vos visites automatiquement ou ajoutez-les à la main. Sur la carte et dans la chronologie, associez travail, repas ou trajets à vos visites, ou créez vos propres activités.

- **Retrouvez un souvenir**  Associez vos photos à des visites ou complétez vos journées passées à partir des images. Explorez les villes et les lieux visités pour retrouver un moment précis.

- **Un voyage, jour après jour**  Revoyez les voyages regroupés automatiquement, ajoutez un ancien séjour ou préparez le prochain. Choisissez les étapes de chaque journée et visualisez tout le parcours sur la carte.

- **Votre rythme au quotidien**  Comparez les distances et le temps passé dans vos lieux préférés. Partagez une carte souvenir et suivez votre progression sur l’Apple Watch ou l’écran verrouillé.

## Confidentialité

Vous choisissez ce que vous enregistrez et partagez. Gérez la localisation et la synchronisation iCloud dans les réglages.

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
