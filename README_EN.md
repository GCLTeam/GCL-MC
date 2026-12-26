<div align="center">
    <img width="92" src="FCL/src/main/res/mipmap-xxxhdpi/ic_launcher.png"></img>
</div>

<h1 align="center">GCL · Graphite Craft Launcher</h1>

<div align="center">

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/GCLTeam/GCL-MC?color=3DDC97)](https://github.com/GCLTeam/GCL-MC/releases)
[![Website](https://img.shields.io/badge/website-gclteam.github.io%2FGCL-MC-3DDC97)](https://gclteam.github.io/GCL-MC/)

</div>

[简体中文](./README.md) | English

> **GCL (Graphite Craft Launcher)** is a free, open-source launcher for Minecraft: Java Edition, rebuilt on [Fold Craft Launcher](https://github.com/FCL-Team/FoldCraftLauncher) (FCL 1.3.5.3) and released under **GPL-3.0**. It runs on Android, Windows and macOS (arm64).

## Current release

The latest stable release is **1.8.0 (18000)**: a brand-new Android interface (mint Liquid Glass, four tabs, push pages and a launch sheet), a runtime page and safe mode; the desktop app is now rebuilt on Electron 33 (Game / Versions / Sites / Me tabs).

| Version | Status | Highlights |
|---|---|---|
| 1.8.0 | Latest stable | New interface (four tabs, push pages, launch sheet); runtime page and safe mode; Electron desktop app (launch engine, external sign-in via authlib-injector, always-latest save migration, patch centre with Ed25519 verification); all legacy FCL pages moved into push pages |
| 1.7.5 | Released | Back exits on a second press; portrait, cutout and gesture-bar support across all pages; new adaptive icon; leftover old-launcher wording and dead links fixed |
| 1.7.0 | Released | Unified instance data layer; folder manager (rename tracking, guarded folders); always-latest save migration (backup first); floating ball; settings hub; home card opens the latest save |
| 1.6.0 | Released | Appearance editor (skin, totem, cape, elytra, shulker box); version aliases and mod project generator; full version list; update check |
| 1.5.0 | Released | First public release: 7 mod loaders, 6 renderers, Microsoft and offline sign-in, version isolation, resource library, touch controls |
| 1.0.0 | Released | Brand baseline on FCL 1.3.5.3, application id `com.gcl.launcher` |

Full history is in [GCL-CHANGELOG.md](GCL-CHANGELOG.md); upstream FCL history stays in [CHANGELOG.md](CHANGELOG.md).

## Download and verification

- GitHub Releases: <https://github.com/GCLTeam/GCL-MC/releases>
- Website: <https://gclteam.github.io/GCL-MC/> (download buttons point to the matching Release assets)
- QQ Channel: **GCLCRAFT2026** (builds mirrored there; feedback welcome)

| Platform | File | Notes |
|---|---|---|
| Android 9+ (64-bit) | `GCL-1.8.0-arm64-v8a.apk` | Standard download, about 90.6 MiB |
| Android 9+ (32-bit) | `GCL-Lite-1.8.0-armeabi-v7a.apk` | GCL Lite for older 32-bit devices, about 86.9 MiB |
| Windows 10 / 11 x64 | `GCL-Desktop-1.8.0-x64.msi` | Electron 33 desktop app, about 87.8 MiB; portable build: `GCL-Desktop-1.8.0-x64-portable.zip` |
| macOS 11+ (Apple silicon) | `GCL-Desktop-1.8.0-arm64.dmg` | Unsigned; right-click and choose Open on first launch |

Each Release includes `SHA256SUMS.txt` (plus `SHA256SUMS-desktop.txt`, `-lite.txt`, `-macos.txt`, `-portable.txt`). Verify with `sha256sum <file>` on Linux / macOS or `certutil -hashfile <file> SHA256` on Windows. Trust only checksums published in GitHub Releases and on the website.

## Features

- Mod loaders: Forge, NeoForge, Fabric, Quilt, LiteLoader, OptiFine, Cleanroom
- Renderers: Krypton Wrapper, GL4ES, Zink, VirGL, MobileGlues, Freedreno / Panfrost
- Accounts: Microsoft and offline sign-in; skins, capes, version isolation
- Resources: mods, modpacks, resource packs, shaders, saves; custom background and colours; touch layout and gamepad mapping
- Since 1.6: appearance editor with a 16×16 pixel canvas, version aliases, mod project generator, full version list, update check
- Since 1.7: folder manager, always-latest save migration, floating ball, settings hub, home card opens the latest save
- Since 1.8: new interface and launch sheet, runtime page (on-demand LWJGL and JRE downloads), safe mode; desktop app with Microsoft and offline sign-in, external sign-in via authlib-injector, patch centre, always-latest save migration

## Building from source

Requirements: JDK 17, Android SDK (compileSdk 35, build-tools 35), NDK 27.0.12077973, CMake 3.22.1.

```bash
# 1. Prepare signing (do not commit)
cp /path/to/your/gcl-key.jks ../gcl-key.jks
cat > local.properties <<EOF
sdk.dir=/path/to/android-sdk
gcl.pwd=your_keystore_password
EOF

# 2. Build arm64-v8a release
./gradlew assembleRelease -Darch=arm64 --no-daemon
# Output: FCL/build/outputs/apk/release/GCL-release-<version>-arm64-v8a.apk
```

Desktop app (`desktop/`, Electron 33, no third-party runtime dependencies): `npm start` to run and `npm test` for unit tests.

GitHub Actions: pushing a `v*` tag runs [`.github/workflows/gcl-release.yml`](.github/workflows/gcl-release.yml). Set `GCL_KEYSTORE_BASE64` (`base64 -w0 gcl-key.jks`) and `GCL_KEYSTORE_PASSWORD` in repository Secrets; the workflow publishes the Release with `SHA256SUMS.txt`.

## License and attribution

- Released under the **GNU General Public License v3.0**; see [LICENSE](LICENSE).
- Redistributions must keep the original attribution, include the full GPL-3.0 text and publish modified source under the same licence.
- Full credits and trademark notices are in [NOTICE.md](NOTICE.md) and on the website's licence page.
- GCL is not affiliated with, sponsored or endorsed by Mojang Studios, Microsoft, NetEase or their affiliates. Minecraft is a trademark of Mojang Studios. GCL does not ship any game files.