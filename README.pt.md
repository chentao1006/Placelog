<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog – Diário de viagens

**Onde ficava aquele café à beira do lago?** Use uma foto para encontrar o café das últimas férias. Veja por onde você passou naquele dia e inclua uma parada na próxima viagem.

[Placelog](https://placelog.ct106.com/?lang=pt) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [Privacidade](privacy.html) · [Suporte](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store-pt-br.svg" height="40" alt="Baixar na App Store"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play-pt-br.png" height="40" alt="Disponível no Google Play"></a>
</p>

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Seu dia no mapa">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Monte seu roteiro dia a dia">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="Como você usa seu tempo?">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Recursos

- **Seu dia no mapa**  Ative o registro de localização para que o Placelog salve automaticamente os lugares que você visitou e quanto tempo ficou em cada um. Escolha uma data e acompanhe o trajeto na linha do tempo.

- **Fotos de cada lugar**  Abra uma visita para ver as fotos que tirou ali. Com fotos que incluem a localização, você também pode acrescentar viagens antigas ao histórico.

- **Monte seu roteiro dia a dia**  Reveja as viagens por ano. Para a próxima, escolha as cidades e as paradas de cada dia e ajuste a ordem das visitas com o mapa à vista.

- **Como você usa seu tempo?**  Compare as distâncias percorridas a cada dia e o tempo dedicado ao esporte ou ao deslocamento para o trabalho. Acompanhe o progresso na Tela Bloqueada ou no Apple Watch.

## Privacidade

Os registros ficam no seu dispositivo. Você pode pausar a gravação a qualquer momento e escolher se deseja sincronizar os dados pelo iCloud.

## Migrar da versão anterior

`com.ct106.difangke` → `com.ct106.placelog`

Mantenha o app anterior instalado e pause o registro. Os dois apps usam os mesmos bancos de dados no dispositivo. Excluir visitas, lugares ou viagens afeta os dois. Nos ajustes de backup, prepare a migração no app anterior e importe no novo. Confira dados e permissões e digite novamente a chave de IA. Se a opção não aparecer, mantenha o app anterior. O JSON não contém todos os dados.

## Desenvolvimento para iOS

iOS 17.6+ · watchOS 10.0+ · [Xcode](ios/Placelog.xcodeproj) · [SwiftData](ios/MIGRATION.md) · [Config.plist](ios/Placelog/Config.plist) · [AGENTS.md](AGENTS.md)

Abra o projeto no Xcode e escolha o esquema Placelog e sua equipe de assinatura. Não envie chaves ao Git. Consulte o guia de migração antes de alterar a assinatura ou o armazenamento.

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

SwiftData · `dfk_v5_stable.store` + `dfk_trip_v1.store` · [ModelContainer](ios/MIGRATION.md)
