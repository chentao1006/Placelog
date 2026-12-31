<p align="center"><img src="assets/brand/placelog-icon.png" width="88" alt="Placelog"></p>

[English](README.md) · [简体中文](README.zh-Hans.md) · [繁體中文](README.zh-Hant.md) · [日本語](README.ja.md) · [한국어](README.ko.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · [Español](README.es.md) · [Português](README.pt.md)

# Placelog – 나의 이동 일지

**지난 여행에서 들렀던 그 카페, 어디였을까요?** 사진 한 장으로 다시 가고 싶은 곳을 찾아보세요. 그날 들른 장소와 이동 경로를 지도에서 확인하고 다음 여행 일정에 넣을 수 있어요.

[Placelog](https://placelog.ct106.com/?lang=ko) · [Android APK](https://placelog.ct106.com/download/placelog.apk) · [개인정보 처리방침](privacy.html) · [지원](https://github.com/chentao1006/Placelog/issues)

<p align="center">
  <a href="https://apps.apple.com/app/id6848995583"><img src="assets/badges/app-store-ko-kr.svg" height="40" alt="App Store에서 다운로드하기"></a>
  <a href="https://play.google.com/store/apps/details?id=com.ct106.placelog"><img src="assets/badges/google-play-ko-kr.png" height="40" alt="Google Play에서 다운로드하기"></a>
</p>

<p align="center">
  <img src="assets/app-store/en/iPhone/01.png" width="31%" alt="하루를 지도에서 돌아보기">
  <img src="assets/app-store/en/iPhone/04.png" width="31%" alt="하루씩 여행 계획 세우기">
  <img src="assets/app-store/en/iPhone/03.png" width="31%" alt="어디에 시간을 썼을까요?">
</p>

[▶ Placelog · iPhone](assets/app-store/en/video/iPhone.mp4) · [iPad](assets/app-store/en/video/iPad.mp4) · [Duo](assets/app-store/en/video/Duo.mp4)

## 기능

- **하루를 지도에서 돌아보기**  위치 기록을 켜면 방문한 장소와 머문 시간이 자동으로 기록돼요. 날짜를 선택하면 그날의 동선을 지도와 타임라인에서 한눈에 볼 수 있어요.

- **사진으로 장소 찾기**  방문 기록을 열면 그곳에서 찍은 사진이 모여 있어요. 위치 정보가 담긴 사진으로 기록을 시작하기 전의 여행도 일지에 남길 수 있어요.

- **하루씩 여행 계획 세우기**  지난 여행을 연도별로 살펴보세요. 다음 여행은 날짜별로 도시와 방문할 곳을 고르고 지도를 보며 순서를 바꿔 보세요.

- **어디에 시간을 썼을까요?**  출퇴근이나 운동에 쓴 시간과 하루 이동 거리를 비교해 보세요. 여행 중에는 잠금 화면이나 Apple Watch에서 진행 상황을 확인할 수 있어요.

## 개인정보 처리방침

기록은 기기에 저장되며 언제든지 일시 정지할 수 있어요. iCloud 동기화는 선택 사항이에요.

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
