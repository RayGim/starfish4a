<p align="center">
  <img src="starfish4a_logo.svg" alt="Starfish4a Logo" width="180" />
</p>

<p align="center">
  <a href="README.md">English</a> | <strong>한국어</strong>
</p>

# Starfish4A (OctoPrint for Android)

> **원조 프로젝트(Upstream) 안내**  
> **Starfish4a**는 **[feelfreelinux/octo4a](https://github.com/feelfreelinux/octo4a)** (OctoPrint for Android)를 기반으로 포크(Fork)하여 현대화한 오픈소스 프로젝트입니다.  
> 원조 `octo4a`의 라이선스(**AGPL-3.0**)와 저작자 표시를 그대로 계승하며, 앱 내 About 화면과 저장소 전체에서 원조 프로젝트의 크레딧을 유지합니다.

## 프로젝트 배경

이 프로젝트는 개발자가 직접 만든 Android 앱 [**PocketCAD Explorer**](https://play.google.com/store/apps/details?id=mobi.pocketcad.explorer)와의 연동 및 개인적인 사용을 목적으로 빌드한 버전입니다.  
처음에는 저 자신과 PocketCAD Explorer를 위해 만들었지만, 최신 환경에서 OctoPrint for Android를 필요로 하는 다른 사용자분들께도 도움이 되기를 바라며 오픈소스로 공개합니다.

---

## Android 지원 범위 (Supported Environment)

| 항목 | 지원 범위 | 비고 |
|---|---|---|
| **Android 버전** | **Android 7.0 (API 24) ~ Android 16 (API 36)** | `minSdk 24` / `targetSdk 28` / `compileSdk 35` |
| **CPU 아키텍처 (ABI)** | **`arm64-v8a`**, **`armeabi-v7a`**, **`x86_64`** | 3-ABI Universal APK (`arm64-v8a`, `x86_64` 16 KB 페이지 크기 지원 / 32비트 `x86` 미지원) |
| **하드웨어 요구 사항** | **USB OTG (USB Host)** 지원 기기 | 3D 프린터 USB 시리얼 연결에 필요 |
| **저장 공간 / 메모리** | 여유 공간 **800 MB 이상** (1 GB 권장), RAM **2 GB 이상** 권장 | 32비트(`armeabi-v7a`) 기기는 최초 설치 시 일부 패키지 빌드로 5~10분 소요될 수 있음 |
| **지원 언어** | **한국어 / 영어** | 앱 UI 및 내장 OctoPrint 2.x 한국어 팩 포함 |

> **참고 (`targetSdk = 28` 유지 이유)**  
> Android 10 이상에서 `targetSdk >= 29` 앱은 내부 저장소의 리눅스 실행 파일(`proot`, Python 등)을 직접 실행할 수 없도록 제한(W^X)됩니다. Starfish4a는 Termux·octo4a 계열과 동일하게 `targetSdk = 28`을 유지하면서, Android 7.0부터 최신 Android 15/16 기기까지 폭넓게 동작하도록 호환성을 보강했습니다.

---

## 주요 특징 및 원조 `octo4a` 대비 변경점

기존 `octo4a`는 외부 `octo4a-bootstrap-builder` 서버에 의존했으나, **Starfish4a**는 외부 부트스트랩 서버 없이 기기 자체에서 최신 환경을 안정적으로 구성하도록 아키텍처를 개선했습니다.

- **오프라인 내장 런타임 (외부 부트스트랩 서버 불필요)**
  - `Alpine Linux 3.21.10` minirootfs(`aarch64`, `armv7`, `x86_64`)와 Termux `proot` 네이티브 바이너리(`libproot.so`, `libproot-loader.so`, `libtalloc.so`, `libandroid-shmem.so`)를 APK 내부에 직접 포함했습니다.
  - 최초 설치 시 Alpine 공식 저장소(`apk`)에서 Python 3.12와 빌드 도구를 설치하고, PyPI에서 **OctoPrint 2.x**를 직접 설치(`pip install OctoPrint`)합니다.
- **범용 3-ABI 단일 APK (GitHub APK 배포 최적화)**
  - `arm64-v8a`, `armeabi-v7a`, `x86_64` 3개 아키텍처를 하나의 Universal APK로 지원합니다.
  - `arm64-v8a` / `x86_64` 네이티브 라이브러리는 Android 15+ **16 KB 페이지 크기** 정렬을 지원합니다.
  - 실행 시 `libproot.so`의 ELF 헤더(`e_machine`)를 직접 판독해 기기 ABI와 일치하는 rootfs를 정확히 선택합니다.
- **폭넓은 Android 버전 호환 (Android 7.0 ~ Android 16)**
  - `minSdk = 24` (Android 7.0 Nougat) ~ `compileSdk = 35` (Android 15/16 실기기 대응), `targetSdk = 28` 유지(Android W^X 실행 제약 우회).
  - `/system/bin/tar`나 `java.nio.file`에 의존하지 않는 순수 Kotlin 압축 해제기(`TarGzExtractor`)로 구형 기기 호환성을 확보했습니다.
  - Android 7–9 환경에서의 조건부 바인드 마운트(`/storage`, `/system`, `/vendor`, `/apex`) 및 Android 10–16 포그라운드 서비스/오버레이 권한 처리가 보강되었습니다.
- **네트워크 표시 이름(별칭) 및 Android 네이티브 mDNS 광고**
  - Android `NsdManager`로 `_octoprint._tcp.` 서비스를 직접 광고하며 기본값으로 `localhost` 대신 스마트폰 기기명을 사용해, 같은 Wi-Fi에 여러 대의 Starfish4a 기기가 있어도 **PocketCAD Explorer** 등 mDNS 클라이언트에서 바로 구분됩니다.
  - **서버** 탭과 **설정 → 서버 설정**에서 별칭을 바로 변경할 수 있으며, OctoPrint 재시작 없이 즉시 mDNS에 반영되고 UTF-8 63바이트 검증, USB 프린터명 추천, `config.yaml`의 `appearance.name` 동기화 및 중복 방지를 위한 내장 `discovery` 플러그인 비활성화를 자동으로 처리합니다.
- **하단 고정 화면 밝기 조절 슬라이더**
  - 3D 프린터 옆에 거치해 사용하는 기기를 위해 **서버** 탭 하단(스크롤 영역 바깥)에 고정된 화면 밝기 조절 슬라이더(`1%`~`100%`)를 제공합니다. 별도의 시스템 설정 권한 없이 앱 창 밝기를 즉시 조절하고, 앱 재실행 및 내장 웹 인터페이스 화면에서도 설정을 유지합니다.
- **전용 로그 탭 및 서버 UI 개선**
  - 실시간 로그 브라우저(자동 스크롤, 텍스트 선택 복사, 공유, `Download/Starfish4a` 저장 지원)를 하단 네비게이션 바의 독립 **로그** 탭으로 분리하고, 좁은 화면에서 상태 카드 텍스트가 잘리지 않도록 줄바꿈 레이아웃을 개선했습니다.
- **원조 `octo4a`와 안전한 공존**
  - 패키지명 및 `applicationId`를 `mobi.pocketcad.starfish4a`로 분리하여 기존 `com.octo4a`와 같은 기기에 나란히 설치할 수 있습니다.

---

## 설치 및 사용 방법 (GitHub Releases APK)

> 이 프로젝트는 Google Play 스토어가 아닌 **GitHub Releases APK**로 직접 배포됩니다.

1. GitHub **Releases** 페이지에서 `Starfish4a-v<version>-universal.apk` 파일을 다운로드해 설치합니다. (필요 시 `SHA256SUMS.txt`로 무결성을 확인할 수 있습니다.)
   - Android 13 이상에서 Google Play 프로텍트의 **"안전하지 않은 앱 차단됨"** 안내가 뜨면, `확인` 대신 **세부정보 더보기 → 무시하고 설치**를 선택해 주세요. *(리눅스 `proot` / Python 실행을 위해 `targetSdk = 28`을 유지하는 Termux·octo4a 계열 앱의 정상적인 안내입니다.)*
   - 만약 APK 설치가 진행되지 않거나 계속 차단되는 경우, **스마트폰을 한 번 재부팅(리붓)한 뒤 다시 설치**하면 해결될 수 있습니다.
2. 기기에 최소 **800 MB 이상의 여유 저장 공간**과 안정적인 Wi-Fi 연결이 필요합니다.
3. 앱 실행 후 **Install OctoPrint**를 눌러 Alpine + Python + OctoPrint 설치를 완료합니다.
4. 안정적인 백그라운드 동작을 위해 시스템 설정에서 **배터리 최적화 제외**를 허용합니다.
5. USB OTG 케이블로 3D 프린터를 연결한 뒤, 같은 네트워크의 브라우저에서 `http://<안드로이드-IP>:5000`으로 접속합니다.

---

## 빌드 및 릴리스 (개발자용)

### 요구 사항
- JDK 17
- Android SDK `platforms;android-35`, `build-tools;35.0.0`
- Android NDK `27.0.12077973`, CMake `3.22.1`

### 로컬 빌드 및 테스트
```bash
# 단위 테스트 실행
./gradlew :app:testDebugUnitTest

# Debug APK 빌드
./gradlew :app:assembleDebug

# Universal Release APK 빌드
./gradlew :app:assembleRelease
```

### Release 서명 설정 (로컬)
1. [`keystore.properties.example`](keystore.properties.example)을 복사해 프로젝트 루트에 `keystore.properties`를 생성합니다. (`keystore.properties`와 `*.jks`는 `.gitignore`에 등록되어 Git에 커밋되지 않습니다.)
2. 실제 키스토어 경로, 비밀번호, Alias를 기입한 뒤 `./gradlew :app:assembleRelease`를 실행합니다.
3. 키스토어 설정이 없으면 로컬 테스트 편의를 위해 자동으로 Debug 키로 서명됩니다.

### GitHub Actions 자동 릴리스
[`.github/workflows/release.yml`](.github/workflows/release.yml)은 `v*` 태그 푸시 또는 수동 실행(`workflow_dispatch`) 시 단위 테스트 후 Universal Release APK와 `SHA256SUMS.txt`를 생성하여 GitHub Release에 자동 업로드합니다.

Repository **Settings → Secrets and variables → Actions**에 다음 시크릿을 등록하면 공식 Release 키로 서명됩니다:
- `KEYSTORE_BASE64`: Release `.jks` 파일을 Base64로 인코딩한 문자열
- `KEYSTORE_PASSWORD`: 키스토어 비밀번호
- `KEY_ALIAS`: 키 별칭 (예: `starfish4a`)
- `KEY_PASSWORD`: 키 비밀번호

---

## 라이선스 및 오픈소스 크레딧

이 프로젝트는 원조 [**feelfreelinux/octo4a**](https://github.com/feelfreelinux/octo4a)와 동일하게 **GNU Affero General Public License v3.0 (AGPL-3.0)** 라이선스로 배포됩니다.

- 전문: [`LICENSE.md`](LICENSE.md)
- 원조 프로젝트 귀속 및 수정 내역 / 서드파티 크레딧: [`NOTICE.md`](NOTICE.md)

### 주요 오픈소스 프로젝트
| 프로젝트 | 역할 | 라이선스 |
|---|---|---|
| **[octo4a](https://github.com/feelfreelinux/octo4a)** (`feelfreelinux`) | 원조 프로젝트 (앱 구조, USB 시리얼 PTY 브리지, 카메라 서버, UI) | AGPL-3.0 |
| **[OctoPrint](https://octoprint.org/)** (`foosel`) | 3D 프린터 웹 서버 (기기 내 PyPI 설치) | AGPL-3.0 |
| **[Termux PRoot](https://github.com/termux/proot)** | 사용자 공간 리눅스 실행 환경 (`libproot.so`, `libproot-loader.so`) | GPL-2.0 |
| **[Samba talloc](https://talloc.samba.org/)** | PRoot 메모리 할당자 (`libtalloc.so`) | LGPL-3.0 |
| **[libandroid-shmem](https://github.com/termux/libandroid-shmem)** | Android SysV 공유 메모리 에뮬레이션 (`libandroid-shmem.so`) | Apache-2.0 |
| **[Alpine Linux](https://alpinelinux.org/)** | 경량 리눅스 루트 파일시스템 (`alpine-minirootfs` 3.21.10) | MIT 외 |
| **[usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android)** | Android USB 시리얼 드라이버 | MIT |

> *Starfish4a 및 octo4a는 비공식 프로젝트이며, OctoPrint 공식 프로젝트와 제휴되어 있지 않습니다.*
