<p align="center"><img src="assets/brand/placelog.svg" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog

**Cada lugar conta um pouco da sua história.** Veja seu dia no mapa, relembre viagens pelas fotos e planeje o próximo passeio. O Placelog reúne visitas e atividades em uma linha do tempo.

[App Store · Versão anterior](https://apps.apple.com/app/id6761982162) · [Privacidade](privacy.html) · [Suporte](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Seu dia no mapa">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Planeje a viagem dia a dia">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="Conheça sua rotina">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Recursos

- **Seu dia no mapa**  Registre visitas automaticamente ou adicione cada uma à mão. Confira a linha do tempo e o mapa. Marque trabalho, refeições e deslocamentos ou crie suas próprias atividades.

- **Relembre momentos**  Vincule fotos às visitas ou use as imagens para completar registros antigos. Explore as cidades e os lugares por onde passou para reencontrar momentos especiais.

- **Planeje a viagem dia a dia**  Veja viagens agrupadas automaticamente, registre viagens passadas ou planeje a próxima. Organize as paradas de cada dia e veja o roteiro completo no mapa.

- **Conheça sua rotina**  Compare as distâncias diárias e o tempo em cada lugar. Compartilhe cartões de recordações e acompanhe a viagem pelo Apple Watch ou pela tela bloqueada.

## Privacidade

Você decide o que registrar e compartilhar. Gerencie o registro de localização e a sincronização com o iCloud nos Ajustes.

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
