<p align="center"><img src="assets/brand/placelog.svg" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog

**Cada lugar cuenta parte de tu historia.** Sigue tu día en el mapa, revive un viaje con tus fotos y organiza la próxima salida. Placelog reúne tus visitas y actividades en una cronología.

[App Store · Versión anterior](https://apps.apple.com/app/id6761982162) · [Privacidad](privacy.html) · [Soporte](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="Tu día en el mapa">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="Organiza tu viaje por días">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="Conoce tus rutinas">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## Funciones

- **Tu día en el mapa**  Registra tus visitas de forma automática o añádelas a mano. Consulta el mapa y la cronología. Asigna actividades como trabajo, comida o desplazamientos y crea tus propias categorías.

- **Recupera tus recuerdos**  Vincula fotos a tus visitas o completa tu historial con imágenes. Busca entre los lugares y las ciudades que visitaste para volver a esos momentos.

- **Organiza tu viaje por días**  Consulta los viajes agrupados automáticamente, añade uno anterior o prepara el siguiente. Ordena las paradas de cada día y consulta el itinerario completo en el mapa.

- **Conoce tus rutinas**  Compara las distancias diarias y el tiempo que pasas en cada lugar. Comparte una tarjeta de recuerdo y sigue tu viaje en el Apple Watch o la pantalla de bloqueo.

## Privacidad

Tú decides qué registrar y compartir. Gestiona el registro de ubicación y la sincronización con iCloud en Ajustes.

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
