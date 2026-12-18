<p align="center"><img src="assets/brand/placelog.svg" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog

**걸어온 길에서 하루를 돌아보세요.** 방문한 장소와 활동이 하나의 타임라인에 모입니다. 지도와 사진으로 지난 여행을 되돌아보고 다음 여행을 하루씩 계획하세요.

[App Store · 이전 버전](https://apps.apple.com/app/id6761982162) · [개인정보 처리방침](privacy.html) · [지원](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="하루의 발자취 기록">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="하루씩 여행 계획하기">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="생활 패턴 살펴보기">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## 기능

- **하루의 발자취 기록**  방문한 장소를 자동으로 기록하거나 직접 추가하세요. 지도와 타임라인에서 하루를 돌아보고 업무, 식사, 출퇴근 등 활동을 지정하거나 새 유형을 만들 수 있습니다.

- **사진으로 만나는 추억**  방문 기록에 사진을 연결하거나 사진으로 빠진 기록을 채우세요. 다녀온 도시와 장소를 따라 소중한 순간을 다시 찾을 수 있습니다.

- **하루씩 여행 계획하기**  자동으로 정리된 여행을 확인하고 지난 여행을 추가하세요. 다음 여행은 날짜별로 방문지를 정하고 전체 경로를 지도에서 살펴볼 수 있습니다.

- **생활 패턴 살펴보기**  날마다 이동한 거리와 자주 머문 장소를 비교하고 추억을 카드로 공유하세요. Apple Watch와 잠금 화면에서도 여행 진행 상황을 확인할 수 있습니다.

## 개인정보 처리방침

무엇을 기록하고 공유할지 직접 결정하세요. 설정에서 위치 기록과 iCloud 동기화를 관리할 수 있습니다.

## 이전 버전에서 옮기기

`com.ct106.difangke` → `com.ct106.placelog`

이전 앱을 유지하고 기록을 중지하세요. 같은 기기에서는 데이터베이스를 공유하므로 방문, 장소, 여행을 삭제하면 두 앱에 모두 반영됩니다. 설정의 백업 메뉴에서 이전 앱의 이전 준비를 마친 뒤 새 앱에서 가져오세요. 데이터와 권한을 확인하고 사용자 AI 키를 다시 입력하세요. 이전 메뉴가 없으면 기존 앱을 유지하세요. JSON만으로는 모든 자료를 복원할 수 없습니다.

## iOS 빌드

iOS 17.6+ · watchOS 10.0+ · [Xcode](ios/Placelog.xcodeproj) · [SwiftData](ios/MIGRATION.md) · [Config.plist](ios/Placelog/Config.plist) · [AGENTS.md](AGENTS.md)

Xcode에서 프로젝트를 열고 Placelog 스킴과 서명 팀을 선택하세요. 키를 커밋하지 마세요. 서명이나 저장소를 변경하기 전에 이전 안내를 확인하세요.

```sh
test -e ios/Placelog/Secrets.plist || plutil -create xml1 ios/Placelog/Secrets.plist
open ios/Placelog.xcodeproj
```

SwiftData · `dfk_v5_stable.store` + `dfk_trip_v1.store` · [ModelContainer](ios/MIGRATION.md)
