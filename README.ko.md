<p align="center">
  <img src="pic/starfish4a_logo.svg" alt="Starfish4a Logo" width="180" />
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

## 스크린샷 및 시연 영상

<table>
  <tr>
    <td align="center">
      <img src="pic/starfish4a.png" alt="Starfish4a 서버 화면" width="300" /><br />
      <sub><strong>Starfish4a 서버 탭</strong><br />OctoPrint 2.x, 네트워크 이름, USB 시리얼, 카메라, 배터리 및 하단 고정 밝기 조절</sub>
    </td>
    <td align="center">
      <img src="pic/pockcad_explorer.png" alt="PocketCAD Explorer 연동 출력 화면" width="300" /><br />
      <sub><strong>PocketCAD Explorer 연동</strong><br />Wi-Fi 3D 출력 및 Starfish4a 호스트 배터리·온도 상태 연동 (<code>:5002/status</code>)</sub>
    </td>
  </tr>
</table>

<p align="center">
  <a href="https://youtu.be/XUPAaLhFZwc">
    <img src="https://img.youtube.com/vi/XUPAaLhFZwc/hqdefault.jpg" alt="PocketCAD Explorer + Starfish4A 무선 3D 출력 시연 영상" width="480" />
  </a><br />
  <a href="https://youtu.be/XUPAaLhFZwc"><strong>▶ YouTube에서 시연 영상 보기</strong></a><br />
  <sub>G-Code 레이어 미리보기, mDNS 자동 탐색, 실시간 웹캠, 출력 중 자동 재연결 및 무선충전 배터리/온도 연동 — 라즈베리파이 없이 구형 안드로이드 폰만으로 무선 출력</sub>
</p>

---

## Android 지원 범위 (Supported Environment)

| 항목 | 지원 범위 | 비고 |
|---|---|---|
| **Android 버전** | **Android 8.0 (API 26) ~ Android 16/17** *(권장 및 실기기 검증)* | `minSdk 24` (Android 7.0 설치 가능하나 비권장) / `targetSdk 28` / `compileSdk 35` |
| **CPU 아키텍처 (ABI)** | **`arm64-v8a`**, **`armeabi-v7a`**, **`x86_64`** | 3-ABI Universal APK (`arm64-v8a`, `x86_64` 16 KB 페이지 크기 지원 / 32비트 `x86` 미지원) |
| **하드웨어 요구 사항** | **USB OTG (USB Host)** 지원 기기 | 3D 프린터 USB 시리얼 연결에 필요 |
| **저장 공간 / 메모리** | 여유 공간 **800 MB 이상** (1 GB 권장), RAM **2 GB 이상** 권장 | 32비트(`armeabi-v7a`) 기기는 최초 설치 시 일부 패키지 빌드로 5~10분 소요될 수 있음 |
| **지원 언어** | **한국어 / 영어** | 앱 UI 및 내장 OctoPrint 2.x 한국어 팩 포함 |

> **Android 7.0 (Nougat) 지원에 대한 현실적인 안내**  
> Starfish4a는 원조 `octo4a`와 동일하게 `minSdk = 24` (Android 7.0)를 유지하고 있으나, **실제 환경에서는 Android 7 기기에서 안정적으로 사용하기 어렵습니다.** 대부분의 Android 7 기기는 구형 리눅스 커널(예: 커널 3.10)과 노후화된 Micro-USB/OTG 하드웨어 구조 때문에 최신 Alpine 3.21 / Python 3.12 / PRoot 환경과 충돌하거나 안정성이 떨어질 수 있습니다. 원활한 사용을 위해 **Android 8.0 (API 26) 이상** 기기를 강력히 권장합니다. (실기기 기준 Android 8 ~ Android 17 검증 완료)

> **참고 (`targetSdk = 28` 유지 이유)**  
> Android 10 이상에서 `targetSdk >= 29` 앱은 내부 저장소의 리눅스 실행 파일(`proot`, Python 등)을 직접 실행할 수 없도록 제한(W^X)됩니다. Starfish4a는 Termux·octo4a 계열과 동일하게 `targetSdk = 28`을 유지하면서, Android 8.0부터 최신 Android 16/17 기기까지 폭넓게 동작하도록 호환성을 보강했습니다.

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
- **폭넓은 Android 버전 호환 (Android 8.0 ~ Android 16/17, `minSdk 24`)**
  - **Android 8.0 (Oreo) ~ Android 17** 실기기 검증 완료 (`compileSdk = 35`, `targetSdk = 28` 유지로 Android W^X 실행 제약 우회 / `minSdk = 24` 유지하되 실사용은 Android 8.0 이상 권장).
  - `/system/bin/tar`나 `java.nio.file`에 의존하지 않는 순수 Kotlin 압축 해제기(`TarGzExtractor`)로 구형 기기 호환성을 확보했습니다.
  - Android 8–9 환경에서의 `/data/user/0 -> /data/data` 경로 정규화(`PROOT_L2S_DIR`) 및 조건부 바인드 마운트(`/storage`, `/system`, `/vendor`, `/apex`), Android 10–17 포그라운드 서비스/오버레이 권한 처리가 보강되었습니다.
- **네트워크 표시 이름(별칭) 및 Android 네이티브 mDNS 광고**
  - Android `NsdManager`로 `_octoprint._tcp.` 서비스를 직접 광고하며 기본값으로 `localhost` 대신 스마트폰 기기명을 사용해, 같은 Wi-Fi에 여러 대의 Starfish4a 기기가 있어도 **PocketCAD Explorer** 등 mDNS 클라이언트에서 바로 구분됩니다.
  - **서버** 탭과 **설정 → 서버 설정**에서 별칭을 바로 변경할 수 있으며, OctoPrint 재시작 없이 즉시 mDNS에 반영되고 UTF-8 63바이트 검증, USB 프린터명 추천, `config.yaml`의 `appearance.name` 동기화 및 중복 방지를 위한 내장 `discovery` 플러그인 비활성화를 자동으로 처리합니다.
- **호스트 기기 및 배터리 상태 API (`:5002/status`)**
  - 경량 HTTP JSON 엔드포인트(`GET http://<안드로이드-IP>:5002/status`, `/api/status` 및 mDNS TXT `app=Starfish4a`, `status_port=5002` 광고)를 통해 카메라 서버(`:5001`)가 꺼져 있어도 배터리 잔량(%), 온도(°C), 충전 상태, 전원 방식(`WIRELESS`, `AC`, `USB`, `NONE`), 과열 여부(`>= 45°C`), 별칭, USB/카메라 상태를 실시간 제공하여 **PocketCAD Explorer** 등에서 원격으로 폰 상태를 모니터링할 수 있습니다.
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

> **장시간 출력 팁 (OTG 전원 · 무선 충전 · 웹캠 활용)**  
> - 저렴한 충전 겸용 OTG Y-케이블은 호스트/충전 모드 충돌로 충전이 안 되거나 USB 연결이 간헐적으로 끊기는 경우가 많습니다. 장시간 안정적인 출력을 위해서는 **무선 충전**(발열을 줄이기 위한 일반 5W~10W 충전 패드/거치대 또는 콘센트 위치 제약이 없고 순간 정전에도 강한 **무선 충전 보조배터리** 추천)**과 단독 OTG 케이블**을 함께 사용하거나 **USB-PD 패스스루 허브**를 사용하는 것을 권장하며, 단자 유격으로 끊기지 않도록 케이블 하중을 고정해 두면 좋습니다.  
> - **무선 충전 + 웹캠 동시 활용 팁**: **무선 충전 거치대**에 스마트폰을 올려 프린터 쪽을 향하게 두고 **설정 → 카메라**에서 **전면 카메라**를 선택하면, 복잡한 배선 없이 무선 충전과 실시간 웹캠 모니터링을 동시에(화면이 꺼진 상태에서도) 깔끔하게 사용할 수 있습니다.

---

## 호스트 상태 및 mDNS 연동 인터페이스 (연동 앱 / 대시보드용)

**PocketCAD Explorer** 같은 연동 앱, Home Assistant, 또는 커스텀 대시보드에서 OctoPrint API 키나 카메라 서버 활성화 여부와 무관하게 mDNS로 Starfish4a 기기를 탐색하고 HTTP로 호스트 기기/배터리 상태를 실시간 조회할 수 있습니다.

### 포트 및 mDNS 광고 정보
| 서비스 | 엔드포인트 / 레코드 | 설명 |
|---|---|---|
| **OctoPrint 웹 / API** | `http://<안드로이드-IP>:5000` | 기본 OctoPrint 서버 |
| **카메라 스트림 (선택)** | `http://<안드로이드-IP>:5001/mjpeg`, `/snapshot` | 카메라 서버 실행 중일 때만 활성 |
| **호스트 상태 API** | `GET http://<안드로이드-IP>:5002/status` (또는 `/api/status`) | Starfish4a 서비스 실행 중 상시 응답 (`CORS *`, `Cache-Control: no-store`) |
| **mDNS 서비스** | `_octoprint._tcp.` (포트 `5000`) | TXT 속성: `path=/`, `app=Starfish4a`, `status_port=5002` |

### `GET /status` JSON 응답 형식
```json
{
  "app": "Starfish4a",
  "version": "0.0.6",
  "alias": "SM-G950N",
  "serverStatus": "Running",
  "octoPrintVersion": "2.0.3",
  "usbConnected": true,
  "cameraRunning": true,
  "battery": {
    "percentage": 95,
    "temperatureC": 32.4,
    "chargeState": "CHARGING",
    "powerSource": "WIRELESS",
    "isOverheating": false
  }
}
```

- 기기에서 배터리 정보를 읽을 수 없는 경우 `battery`는 `null`일 수 있습니다.
- `battery.chargeState`: `"CHARGING"` | `"FULL"` | `"DISCHARGING"`
- `battery.powerSource`: `"WIRELESS"` | `"AC"` | `"USB"` | `"DOCK"` | `"NONE"` | `"UNKNOWN"`
- `battery.isOverheating`: `temperatureC >= 45.0`일 때 `true`
- **클라이언트 연동 권장 방식**: mDNS 탐색 시 TXT 속성의 `app=Starfish4a`와 `status_port`(기본값 `5002`)를 확인해 폴링합니다. IP를 직접 입력한 경우에는 최초 연결 시 짧은 타임아웃(예: 1.5초)으로 `GET http://<IP>:5002/status`를 1회 조회해 `"app": "Starfish4a"`가 확인될 때만 주기적 폴링을 수행하고, 응답이 없으면 일반 OctoPrint 서버로 간주해 생략합니다.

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
