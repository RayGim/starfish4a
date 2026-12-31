<p align="center">
  <img src="pic/starfish4a_logo.svg" alt="Starfish4a Logo" width="180" />
</p>

<p align="center">
  <strong>English</strong> | <a href="README.ko.md">한국어</a>
</p>

# Starfish4A (OctoPrint for Android)

> **Upstream Project Attribution**  
> **Starfish4a** is a modernized open-source fork of **[feelfreelinux/octo4a](https://github.com/feelfreelinux/octo4a)** (OctoPrint for Android).  
> It preserves the original **AGPL-3.0** license and full upstream attribution throughout the repository and the in-app About screen.

## Project Background

This project was originally built for personal use and for integration with my own Android app, **[PocketCAD Explorer](https://play.google.com/store/apps/details?id=mobi.pocketcad.explorer)**.  
While it started as a personal build for PocketCAD Explorer, it is shared publicly as open source in the hope that it helps anyone who needs OctoPrint for Android on modern devices.

## Screenshots & Demo Video

<table>
  <tr>
    <td align="center">
      <img src="pic/starfish4a.png" alt="Starfish4a Server Dashboard" width="300" /><br />
      <sub><strong>Starfish4a Server Tab</strong><br />OctoPrint 2.x, network alias, USB serial, camera, battery &amp; pinned brightness control</sub>
    </td>
    <td align="center">
      <img src="pic/pockcad_explorer.png" alt="PocketCAD Explorer Wi-Fi Printing with Starfish4a" width="300" /><br />
      <sub><strong>PocketCAD Explorer Integration</strong><br />Wi-Fi 3D printing, live status &amp; Starfish4a host battery/temperature telemetry (<code>:5002/status</code>)</sub>
    </td>
  </tr>
</table>

<p align="center">
  <a href="https://youtu.be/XUPAaLhFZwc">
    <img src="https://img.youtube.com/vi/XUPAaLhFZwc/hqdefault.jpg" alt="PocketCAD Explorer + Starfish4A Wireless 3D Printing Demo" width="480" />
  </a><br />
  <a href="https://youtu.be/XUPAaLhFZwc"><strong>▶ Watch Demo on YouTube</strong></a><br />
  <sub>G-Code layer preview, mDNS auto-discovery, live webcam, mid-print auto-reconnect &amp; wireless charging telemetry — no Raspberry Pi required</sub>
</p>

---

## Supported Android Versions & Environment

| Category | Supported Range | Notes |
|---|---|---|
| **Android Versions** | **Android 8.0 (API 26) – Android 16/17** *(recommended & tested)* | `minSdk 24` (Android 7.0 installable, not recommended) / `targetSdk 28` / `compileSdk 35` |
| **CPU Architectures (ABI)** | **`arm64-v8a`**, **`armeabi-v7a`**, **`x86_64`** | 3-ABI Universal APK (16 KB page-size aligned for `arm64-v8a` & `x86_64`; 32-bit `x86` not supported) |
| **Hardware Requirement** | **USB OTG (USB Host)** support | Required to connect to a 3D printer over USB serial |
| **Storage & Memory** | **800 MB+ free storage** (1 GB recommended), **2 GB+ RAM** recommended | On 32-bit (`armeabi-v7a`) devices, first-time setup may take 5–10 minutes due to compiling some Python wheels |
| **Languages** | **English / Korean** | Includes localized app UI and a bundled Korean language pack for OctoPrint 2.x |

> **Practical Note on Android 7.0 (Nougat)**  
> Although Starfish4a retains `minSdk = 24` (Android 7.0) from upstream `octo4a`, **Android 7 devices are difficult to use reliably in practice**. Many Android 7 phones ship with legacy Linux kernels (such as kernel 3.10) and aging Micro-USB/OTG hardware that conflict with modern Alpine 3.21 / Python 3.12 / PRoot requirements. **Android 8.0 (API 26) or newer** is strongly recommended (tested on real devices from Android 8 through Android 17).

> **Why `targetSdk = 28` is retained**  
> Starting with Android 10, apps targeting API 29+ are blocked by W^X restrictions from executing Linux binaries (`proot`, Python, etc.) from their internal app data directory. Like Termux and the original `octo4a`, Starfish4a keeps `targetSdk = 28` while adding compatibility handling across Android 8.0 through Android 16/17.

---

## Key Features & Changes from Upstream `octo4a`

While the original `octo4a` relied on an external `octo4a-bootstrap-builder` server, **Starfish4a** bundles the Linux runtime directly inside the APK so devices can set up a fresh environment independently.

- **Offline Bundled Runtime (No External Bootstrap Server Required)**
  - Bundles `Alpine Linux 3.21.10` minirootfs (`aarch64`, `armv7`, `x86_64`) and Termux `proot` native binaries (`libproot.so`, `libproot-loader.so`, `libtalloc.so`, `libandroid-shmem.so`) directly inside the APK.
  - On first launch, installs Python 3.12 and build tools from official Alpine repositories (`apk`), then installs **OctoPrint 2.x** directly from PyPI (`pip install OctoPrint`).
- **Universal 3-ABI Single APK (Optimized for GitHub Releases)**
  - Supports `arm64-v8a`, `armeabi-v7a`, and `x86_64` in one Universal APK.
  - Native libraries for `arm64-v8a` and `x86_64` support Android 15+ **16 KB page-size** alignment.
  - Inspects the ELF header (`e_machine`) of the extracted `libproot.so` at runtime to pick the exact matching Alpine rootfs architecture.
- **Wide Android Compatibility (Android 8.0 – Android 16/17, `minSdk 24`)**
  - Verified on real devices from **Android 8.0 (Oreo)** through **Android 17** with `compileSdk = 35` and `targetSdk = 28` (`minSdk = 24` retained, though Android 8.0+ is recommended in practice).
  - Uses a pure-Kotlin archive extractor (`TarGzExtractor`) with no dependency on `/system/bin/tar` or `java.nio.file`, improving compatibility on older devices.
  - Includes canonicalized `PROOT_L2S_DIR` paths (for `/data/user/0 -> /data/data` symlinks) and conditional bind mounts (`/storage`, `/system`, `/vendor`, `/apex`) for Android 8–9, plus updated foreground service / overlay permission handling for Android 10–17.
- **Network Display Name (Alias) & Native Android mDNS Discovery**
  - Advertises `_octoprint._tcp.` directly via Android `NsdManager` using a friendly display name (defaulting to the device name instead of `localhost`), so multiple Starfish4a phones on the same Wi-Fi network are immediately distinguishable in **PocketCAD Explorer** and other mDNS clients.
  - Editable from both the **Server** tab and **Settings → Server settings** with instant mDNS updates (no OctoPrint restart required), UTF-8 63-byte validation, optional USB printer name suggestions, and automatic sync to `appearance.name` in `config.yaml` (while disabling OctoPrint's built-in `discovery` plugin to prevent duplicate listings).
- **Host Device & Battery Telemetry API (`:5002/status`)**
  - Exposes a lightweight JSON endpoint (`GET http://<android-ip>:5002/status` and `/api/status`, advertised via mDNS TXT `app=Starfish4a`, `status_port=5002`) reporting host battery percentage, temperature (°C), charging state, power source (`WIRELESS`, `AC`, `USB`, `NONE`), overheating flag (`>= 45°C`), alias, and USB/camera status—even when the camera server (`:5001`) is off—so companion apps like **PocketCAD Explorer** can monitor phone battery health remotely.
- **Pinned In-App Screen Brightness Control**
  - Adds a fixed screen brightness slider (`1%`–`100%`) pinned to the bottom of the **Server** tab (outside the scroll view) for quick dimming on dedicated printer-side phones—no `WRITE_SETTINGS` permission required—and persists the level across restarts and the built-in Web Interface.
- **Dedicated Logs Tab & Improved Server UI**
  - Moves the live log viewer (with auto-scroll, selectable text, sharing, and export to `Download/Starfish4a`) into a dedicated **Logs** tab in the bottom navigation bar, and improves multi-line text wrapping on narrow screens.
- **Safe Side-by-Side Coexistence with `octo4a`**
  - Uses a separate package name and `applicationId` (`mobi.pocketcad.starfish4a`), allowing installation alongside the original `com.octo4a`.

---

## Installation & Usage (GitHub Releases APK)

> This app is distributed directly via **GitHub Releases APK**, not Google Play.

1. Download `Starfish4a-v<version>-universal.apk` from the GitHub **Releases** page and install it. (Optionally verify checksums using `SHA256SUMS.txt`.)
   - On Android 13+, if Google Play Protect shows **"Unsafe app blocked"**, tap **More details → Install anyway** instead of `OK`. *(This is standard for Termux / octo4a-style apps that retain `targetSdk = 28` to run Linux `proot` / Python binaries.)*
   - If installation fails to proceed or remains blocked, **reboot your phone once and try installing again**.
2. Make sure your device has at least **800 MB of free storage** and a stable Wi-Fi connection.
3. Open the app and tap **Install OctoPrint** to complete the Alpine + Python + OctoPrint setup.
4. Exclude the app from **battery optimization** in Android settings for reliable background operation.
5. Connect your 3D printer via a USB OTG cable and open `http://<android-ip>:5000` in a browser on the same network.

> **Tip for Long Prints (OTG Power, Wireless Charging & Camera)**  
> - Inexpensive OTG + charging Y-cables often fail to charge or cause intermittent USB disconnects because they conflict with USB host/device mode switching. For stable multi-hour prints, use **wireless charging** (a standard 5W–10W pad/stand or a **wireless-charging power bank** is especially convenient and helps ride out brief power interruptions while keeping heat low) **paired with a dedicated OTG cable**, or use a **USB-PD pass-through hub**—and secure the cable near the phone port to avoid mechanical strain.  
> - **Webcam + Wireless Charging Tip**: Placing your phone on a **wireless charging stand** facing the printer and selecting the **front camera** in **Settings → Camera** lets you run wireless charging and live webcam monitoring simultaneously with zero cable clutter (even with the screen turned off).

---

## Host Telemetry & mDNS Interface (For Companion Apps)

Companion apps (such as **PocketCAD Explorer**), Home Assistant, or custom dashboards can discover Starfish4a instances over mDNS and query host device/battery telemetry over HTTP without requiring an OctoPrint API key or an active camera stream.

### Ports & mDNS Discovery
| Service | Endpoint / Record | Details |
|---|---|---|
| **OctoPrint Web / API** | `http://<android-ip>:5000` | Standard OctoPrint server |
| **Camera Stream (optional)** | `http://<android-ip>:5001/mjpeg`, `/snapshot` | Active only when the camera server is enabled |
| **Host Telemetry API** | `GET http://<android-ip>:5002/status` (or `/api/status`) | Always active while Starfish4a service runs (`CORS *`, `Cache-Control: no-store`) |
| **mDNS Service** | `_octoprint._tcp.` (port `5000`) | TXT attributes: `path=/`, `app=Starfish4a`, `status_port=5002` |

### `GET /status` JSON Response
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

- `battery` may be `null` if the device does not report battery telemetry.
- `battery.chargeState`: `"CHARGING"` | `"FULL"` | `"DISCHARGING"`
- `battery.powerSource`: `"WIRELESS"` | `"AC"` | `"USB"` | `"DOCK"` | `"NONE"` | `"UNKNOWN"`
- `battery.isOverheating`: `true` when `temperatureC >= 45.0`
- **Client detection pattern**: When discovered via mDNS, check TXT `app=Starfish4a` and read `status_port` (default `5002`). For manually entered IPs, probe `GET http://<ip>:5002/status` once with a short timeout (e.g., 1.5s) and verify `"app": "Starfish4a"`; if unreachable, treat the host as standard OctoPrint and skip further telemetry polling.

---

## Building & Releasing (For Developers)

### Requirements
- JDK 17
- Android SDK `platforms;android-35`, `build-tools;35.0.0`
- Android NDK `27.0.12077973`, CMake `3.22.1`

### Local Build & Tests
```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Build Debug APK
./gradlew :app:assembleDebug

# Build Universal Release APK
./gradlew :app:assembleRelease
```

### Release Signing (Local)
1. Copy [`keystore.properties.example`](keystore.properties.example) to `keystore.properties` in the project root. (`keystore.properties` and `*.jks` are listed in `.gitignore` and never committed.)
2. Fill in your keystore path, passwords, and key alias, then run `./gradlew :app:assembleRelease`.
3. If no release keystore is configured, the build falls back to the Debug signing key for convenient local testing.

### Automated GitHub Actions Releases
[`.github/workflows/release.yml`](.github/workflows/release.yml) runs unit tests and automatically builds and uploads the Universal Release APK and `SHA256SUMS.txt` to GitHub Releases when a `v*` tag is pushed (or via manual `workflow_dispatch`).

Configure these repository secrets under **Settings → Secrets and variables → Actions** for official Release signing:
- `KEYSTORE_BASE64`: Base64-encoded Release `.jks` keystore file
- `KEYSTORE_PASSWORD`: Keystore password
- `KEY_ALIAS`: Key alias (e.g., `starfish4a`)
- `KEY_PASSWORD`: Key password

---

## License & Open-Source Credits

Like the upstream **[feelfreelinux/octo4a](https://github.com/feelfreelinux/octo4a)** project, Starfish4a is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**.

- Full license text: [`LICENSE.md`](LICENSE.md)
- Upstream attribution, modifications, and third-party notices: [`NOTICE.md`](NOTICE.md)

### Key Open-Source Components
| Project | Role | License |
|---|---|---|
| **[octo4a](https://github.com/feelfreelinux/octo4a)** (`feelfreelinux`) | Upstream project (app architecture, USB serial PTY bridge, camera server, UI) | AGPL-3.0 |
| **[OctoPrint](https://octoprint.org/)** (`foosel`) | 3D printer web server (installed on-device from PyPI) | AGPL-3.0 |
| **[Termux PRoot](https://github.com/termux/proot)** | Userspace Linux execution environment (`libproot.so`, `libproot-loader.so`) | GPL-2.0 |
| **[Samba talloc](https://talloc.samba.org/)** | Memory allocator used by PRoot (`libtalloc.so`) | LGPL-3.0 |
| **[libandroid-shmem](https://github.com/termux/libandroid-shmem)** | Android SysV shared memory emulation (`libandroid-shmem.so`) | Apache-2.0 |
| **[Alpine Linux](https://alpinelinux.org/)** | Lightweight Linux rootfs (`alpine-minirootfs` 3.21.10) | MIT & others |
| **[usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android)** | Android USB serial driver | MIT |

> *Starfish4a and octo4a are unofficial projects and are not affiliated with the official OctoPrint project.*
