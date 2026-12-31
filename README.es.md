<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog – Diario de viajes

**¿Dónde estaba aquel café junto al lago?** Encuentra el café de tus últimas vacaciones a partir de una foto. Repasa el recorrido de aquel día y añade una parada a tu próximo viaje.

[Placelog](https://placelog.ct106.com/?lang=es) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [Privacidad](privacy.html) · [Soporte](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store-es-es.svg" height="40" alt="Descargar en el App Store"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play-es-es.png" height="40" alt="Disponible en Google Play"></a>
</p>

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Tu día en el mapa">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Organiza el viaje día a día">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="¿A qué dedicas tu tiempo?">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Funciones

- **Tu día en el mapa**  Activa el registro de ubicación para que Placelog guarde automáticamente dónde paras y cuánto tiempo te quedas. Elige una fecha y sigue tu recorrido en orden cronológico.

- **Recuerdos de cada lugar**  Abre una visita para ver las fotos que hiciste allí. Con las fotos que incluyen la ubicación también puedes completar tu historial con viajes anteriores.

- **Organiza el viaje día a día**  Consulta tus viajes por año. Elige las ciudades y las paradas de cada día y cambia el orden de las visitas mientras miras el mapa.

- **¿A qué dedicas tu tiempo?**  Compara las distancias que recorres cada día y el tiempo que dedicas al deporte o a ir al trabajo. Sigue tu recorrido en la pantalla de bloqueo o en el Apple Watch.

## Privacidad

Tus registros se guardan en el dispositivo. Puedes pausarlos cuando quieras y activar la sincronización con iCloud si lo deseas.

## Migrar desde la versión anterior

`com.ct106.difangke` → `com.ct106.placelog`

Conserva la app anterior y pausa el registro. Ambas comparten las bases de datos del dispositivo. Si borras una visita, lugar o viaje, se eliminará en ambas. En los ajustes de copia de seguridad, prepara la migración en la app anterior e importa en la nueva. Revisa datos y permisos y vuelve a introducir tu clave de IA. Si falta la opción, conserva la app anterior. El archivo JSON no incluye todos los datos.

## Desarrollo para iOS

iOS 17.6+ · watchOS 10.0+ · [Xcode](ios/Placelog.xcodeproj) · [SwiftData](ios/MIGRATION.md) · [Config.plist](ios/Placelog/Config.plist) · [AGENTS.md](AGENTS.md)

Abre el proyecto en Xcode y elige el esquema Placelog y tu equipo de firma. No subas claves a Git. Consulta la guía de migración antes de cambiar la firma o el almacenamiento.

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

SwiftData · `dfk_v5_stable.store` + `dfk_trip_v1.store` · [ModelContainer](ios/MIGRATION.md)
