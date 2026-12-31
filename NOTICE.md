# Attribution & Modification Notice

## Original Upstream Project

**Starfish4a** is a fork of **octo4a (OctoPrint for Android)**, originally created and maintained by **feelfreelinux** and its contributors:

- **Original Project**: [feelfreelinux/octo4a](https://github.com/feelfreelinux/octo4a)
- **Original License**: GNU Affero General Public License v3.0 (`AGPL-3.0`)

In accordance with Section 5 of the GNU Affero General Public License v3.0 (`LICENSE.md`), this repository:
1. Preserves the verbatim `AGPL-3.0` license text in [`LICENSE.md`](LICENSE.md).
2. Preserves all original attribution and credit links to `feelfreelinux/octo4a` (including within the in-app About screen).
3. Remains licensed as a whole under the GNU Affero General Public License v3.0 (`AGPL-3.0`).

## Summary of Modifications in Starfish4a

Modified from upstream `feelfreelinux/octo4a` (2026):
- Replaced the external `octo4a-bootstrap-builder` download pipeline with bundled offline **Alpine Linux 3.21.10** minirootfs archives (`aarch64`, `armv7`, `x86_64`) and **Termux `proot`** native libraries packaged directly in `jniLibs`.
- Migrated on-device installation to install Python 3.12 and **OctoPrint 2.x** directly from Alpine `apk` repositories and PyPI (`pip install OctoPrint`).
- Added a pure-Kotlin `.tar.gz` extractor (`TarGzExtractor`) with POSIX/USTAR/GNU/PAX, symlink, hardlink, and permission support, eliminating reliance on device `/system/bin/tar` or `java.nio.file`.
- Expanded multi-ABI support (`arm64-v8a`, `armeabi-v7a`, `x86_64`) with 16 KB page-size alignment (`arm64-v8a` / `x86_64`) and ELF `e_machine` rootfs auto-detection.
- Improved compatibility across Android 8.0 (API 26) through Android 16/17 (retaining `minSdk 24`), including canonicalized `PROOT_L2S_DIR` paths for Android 8–9 (`/data/user/0 -> /data/data` symlinks), conditional bind mounts in `entrypoint.sh`, and modern foreground service / overlay handling.
- Hardened USB OTG serial connection cleanup, detach recovery, and permission request deduplication, and added direct host filesystem verification in `OctoPrintHandlerRepository` to prevent false-positive corrupted installation alerts.
- Added user-configurable network display name (Alias) and native Android mDNS (`NsdManager`) discovery advertising `_octoprint._tcp.` with `status_port=5002`.
- Added a lightweight host telemetry HTTP server (`DeviceStatusServer` on port `5002`, `GET /status`) exposing app version, alias, server status, USB/camera state, and host battery level/temperature/charging source for companion clients.
- Added UI and localization improvements, including a dedicated Logs tab, pinned screen brightness slider, Korean UI translations, and a bundled OctoPrint 2.x Korean language pack.
- Changed Android `applicationId`, `namespace`, Kotlin/Java packages, C++ JNI symbols, and broadcast actions from `com.octo4a` to `mobi.pocketcad.starfish4a` so Starfish4a can coexist cleanly alongside the original `octo4a` app.
- Added automated Release signing configuration and GitHub Actions Universal APK release workflow.

## Third-Party Open Source Components

- **[octo4a](https://github.com/feelfreelinux/octo4a)** — Original Android app architecture, USB serial PTY bridge, camera server, and UI (AGPL-3.0)
- **[OctoPrint](https://octoprint.org/)** by Gina Häußge (`foosel`) — Installed on-device at runtime via PyPI (AGPL-3.0)
- **[Termux PRoot](https://github.com/termux/proot)** (`libproot.so`, `libproot-loader.so`) — User-space chroot/mount emulation (GPL-2.0)
- **[Samba talloc](https://talloc.samba.org/)** (`libtalloc.so`) — Hierarchical memory allocator used by PRoot (LGPL-3.0)
- **[libandroid-shmem](https://github.com/termux/libandroid-shmem)** (`libandroid-shmem.so`) — SysV shared memory emulation on Android (Apache-2.0)
- **[Alpine Linux](https://alpinelinux.org/)** (`alpine-minirootfs` 3.21.10) — Lightweight musl/BusyBox Linux rootfs (MIT and various OSI-approved licenses)
- **[usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android)** — Android USB host serial driver library (MIT)
- **[NanoHTTPD](https://github.com/NanoHttpd/nanohttpd)** — Lightweight embedded HTTP server used for the MJPEG camera stream (`:5001`) and host status API (`:5002`) (BSD-3-Clause)
- **[ZXing](https://github.com/zxing/zxing)** (`com.google.zxing:core`) — QR code generation for server URLs (Apache-2.0)
