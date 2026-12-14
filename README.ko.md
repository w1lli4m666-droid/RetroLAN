<p align="center"><img src="assets/retrolan-logo.svg" width="88" height="88" alt="RetroLAN"></p>

# RetroLAN

[English](README.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [日本語](README.ja.md) · **[한국어](README.ko.md)**

Android TV 박스에서 레트로 게임을 즐기고 스마트폰을 무선 게임패드로 사용하세요. 게임은 TV 박스에서 실행하므로 스마트폰에는 별도 앱 없이 브라우저만 있으면 됩니다.

**언어:** RetroLAN은 기기의 언어 설정을 따르며, 지원하지 않는 언어는 영어로 표시합니다. 오른쪽 위 깃발에서 영어, 중국어 간체·번체, 일본어, 한국어를 선택할 수 있습니다.

## 시작하기

[빌드 가이드](docs/BUILDING.md)를 따라 이 저장소에서 APK를 만들 수 있습니다.

1. **Android 4.4(API 19) 이상**을 실행하는 **ARMv7 또는 x86** TV 박스에 APK를 설치합니다. TV 박스와 스마트폰을 신뢰할 수 있는 동일한 홈 네트워크에 연결합니다.
2. TV 리모컨으로 오른쪽 위의 원격 제어 버튼을 선택하고 확인을 누릅니다. 스마트폰으로 QR 코드를 스캔해 브라우저에서 엽니다. iPhone에서는 Safari를 사용하세요.
3. 압축하지 않은 **NES/FC**(`.nes`) 또는 **게임보이 어드밴스**(`.gba`) ROM을 업로드합니다. TV에서 3×3 게임 목록으로 돌아가 게임을 실행합니다.
4. 스마트폰에서 게임패드 화면을 열고 기기를 가로로 돌립니다. 게임에 맞춰 버튼 배치가 바뀌며 GBA 게임에는 L과 R 버튼도 표시됩니다.

## 주요 기능

- **표지 이미지:** RetroLAN은 기기에서 ROM을 식별합니다. 자동 매칭을 켜면 스마트폰이 Libretro에서 해당 표지를 다운로드합니다. ROM은 Libretro로 전송하지 않습니다. PNG 또는 JPEG 이미지를 직접 올릴 수도 있습니다.
- **빠른 저장:** ROM마다 게임 내 저장과 별개로 빠른 저장 슬롯이 하나씩 있습니다. 다시 저장하면 이전 빠른 저장을 덮어씁니다.
- **되감기:** 버튼을 길게 누르면 방금 플레이한 화면이 거꾸로 재생됩니다. 버튼을 놓으면 그 지점에서 게임을 이어갑니다. 현재 게임을 실행하는 동안에만 최대 약 10초의 기록이 남으며 게임에 따라 더 짧을 수 있습니다.

## 코드 구성

- [`app/src/main/java/`](app/src/main/java/): TV 인터페이스, 게임 라이브러리, 오디오, 저장 상태 및 LAN 서버
- [`app/src/main/assets/index.html`](app/src/main/assets/index.html): 휴대전화 브라우저 컨트롤러와 ROM 업로드
- [`app/src/main/cpp/`](app/src/main/cpp/): JNI 브리지와 FCEUmm(NES) 및 mGBA(GBA) 코어
- [`scripts/`](scripts/): Android APK 및 네이티브 코드 빌드 스크립트
- [`tests/`](tests/): 호스트 테스트와 자체 제작 진단용 ROM 생성기

Linux x86-64에서 JDK 17, Android API 19, Build-Tools 35.0.0, NDK r25c, ECJ 3.40.0, CMake 3.x로 빌드합니다. 도구 경로는 가이드를 참고하세요.

```bash
RETROLAN_GBA=1 ./scripts/build-apk.sh
```

## 테스트 환경 및 제한 사항

사용 권한이 있는 ROM만 이용하세요. 상용 게임 ROM과 BIOS 파일은 포함되어 있지 않습니다. 페어링은 로컬 네트워크에서 HTTP를 사용합니다. 이 서비스를 인터넷에 공개하지 마세요.
