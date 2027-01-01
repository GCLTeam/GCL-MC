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

The latest Android release is **GV1.0.23 (100023)**: "Me → Building list → Online building library" connects to the **GCL Open Structure Library** (29 open-source structures read from `buildings/index.json` on the website; each entry is confirmed, downloaded into the local building library in a category folder and verified against its SHA-256; direct download falls back to raw, ghproxy, gh-proxy and jsDelivr mirrors). The latest desktop release is **1.8.2** (building list added to the Me page).

| Version | Platform | Status | Highlights |
|---|---|---|---|
| GV1.0.23 | Android | Latest (100023) | Online building library: 29 entries from the GCL Open Structure Library (`Schem-at/Nucleation` MIT ×25, `OpenBagTwo/Schematics` AGPL-3.0 ×4); SHA-256 verified downloads saved into category folders; direct + mirror fallback; fixed the first build's URLs (`files/` prefix, space encoding, raw / jsDelivr mirrors) |
| 1.8.2 | Desktop | Latest | Building list on the Me page (import, refresh, delete local structure files); Windows MSI, portable zip and macOS arm64 DMG (unsigned) |
| GV1.0.22 | Android | Released | Update-check false positive fixed (GV / v prefix stripped before comparing); in-app update download handed to the system installer; "Building list" page added |
| GV1.0.21 | Android | Released | Pixel grid for 3D painting (skin 64×64, cape 64×32); legacy FCL download / account / controller / settings pages removed; English string templates completed |
| GV1.0.2 | Android | Released | Five-tab bottom bar and standalone Download page (Modrinth + CurseForge); 3D preview card and rewritten 3D painting; custom home hero image; dark first-run and dialog styling |
| GV1.0.1 | Android | Released | In-app download centre, mod search and update check, download queue, modpack import, UI scale (6 steps), plugin manager, multiplayer mode switch, key layout import |
| GV1.0 | Android | Released | First release after the version reset: startup self-check, renderer switch entry, automatic save backup, safe mode, directory content pages |
| 1.8.1 and earlier | Android / Desktop | Archived | Public beta (public since 1.5.0; 1.8.1 was the last public beta) |

Version stages: v1.0.0–v1.4.0 are **Beta** builds (internal testing); v1.5.0–v1.8.1 are **public beta** builds; since **GV1.0** small patches append to the current version (GV1.0.1 → GV1.0.2 → GV1.0.21 → GV1.0.22 → GV1.0.23) instead of opening a new minor line such as GV1.0.3.

Full history is in [GCL-CHANGELOG.md](GCL-CHANGELOG.md); upstream FCL history stays in [CHANGELOG.md](CHANGELOG.md).

## Download and verification

- GitHub Releases: <https://github.com/GCLTeam/GCL-MC/releases>
- Website: <https://gclteam.github.io/GCL-MC/> (download buttons point to the matching Release assets)
- Open structure library: <https://gclteam.github.io/GCL-MC/buildings/> (data source of the in-app "Online building library": `index.json`, 29 structure files and the `GCL-OpenStructures-1.0.zip` bundle)
- QQ Channel: **GCLCRAFT2026** (builds mirrored there; feedback welcome)

| Platform | File | Notes |
|---|---|---|
| Android 9+ (64-bit) | `GCL-GV1.0.23-arm64-v8a.apk` | Latest, about 78.3 MiB; SHA-256 in the Release's `SHA256SUMS.txt` |
| Windows 10 / 11 x64 | `GCL-Desktop-1.8.2-x64.msi` | Electron 33 desktop app, about 87.8 MiB; portable build: `GCL-Desktop-1.8.2-x64-portable.zip`, about 113 MiB |
| macOS 11+ (Apple silicon) | `GCL-Desktop-1.8.2-arm64.dmg` | Unsigned; right-click and choose Open on first launch; about 93.7 MiB |
| Android 9+ (32-bit) | `GCL-Lite-1.8.1-armeabi-v7a.apk` | GCL Lite for older 32-bit devices, about 74.3 MiB; no 32-bit build has shipped in the GV1.0 series yet, still public beta 1.8.1 |
| Older releases | `GCL-1.8.1-arm64-v8a.apk`, `GCL-Desktop-1.8.1-*`, etc. | See previous tags on GitHub Releases |

Each Release includes `SHA256SUMS.txt` (plus `SHA256SUMS-desktop.txt`, `-macos.txt`, `-portable.txt`). Verify with `sha256sum <file>` on Linux / macOS or `certutil -hashfile <file> SHA256` on Windows. Trust only checksums published in GitHub Releases and on the website.

## Features

- Mod loaders: Forge, NeoForge, Fabric, Quilt, LiteLoader, OptiFine, Cleanroom
- Renderers: Krypton Wrapper, GL4ES, Zink, VirGL, MobileGlues, Freedreno / Panfrost
- Accounts: Microsoft and offline sign-in; skins, capes, version isolation
- Resources: mods, modpacks, resource packs, shaders, saves; custom background and colours; touch layout and gamepad mapping
- Since 1.6: appearance editor with a 16×16 pixel canvas, version aliases, mod project generator, full version list, update check
- Since 1.7: folder manager, always-latest save migration, floating ball, settings hub, home card opens the latest save
- Since 1.8: new interface and launch sheet, runtime page (on-demand LWJGL and JRE downloads), safe mode; desktop app with Microsoft and offline sign-in, external sign-in via authlib-injector, patch centre, always-latest save migration
- Since GV1.0: five-tab bottom bar (Play / Versions / Download / Multiplayer / Me) and standalone Download page (Modrinth and CurseForge); 3D preview card and pixel grid in 3D painting; building list and online building library (29 open structures, SHA-256 verified downloads); in-app update download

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

GitHub Actions:

- Android: pushing a `gv*` tag runs [`.github/workflows/gcl-release.yml`](.github/workflows/gcl-release.yml), builds the arm64-v8a APK and publishes the Release (body taken from `docs/releases/<tag>.md` when present). The workflow can also be run manually with `arch` set to `arm64 / x86_64 / arm / x86 / all`; manual runs only upload build artifacts and publish no Release (`x86_64` is meant for emulator testing). Set `GCL_KEYSTORE_BASE64` (`base64 -w0 gcl-key.jks`) and `GCL_KEYSTORE_PASSWORD` in repository Secrets.
- Desktop: pushing a `v*` tag runs [`.github/workflows/gcl-desktop-msi.yml`](.github/workflows/gcl-desktop-msi.yml) and produces the Windows MSI, portable zip and macOS arm64 DMG.

## License and attribution

- Released under the **GNU General Public License v3.0**; see [LICENSE](LICENSE).
- Redistributions must keep the original attribution, include the full GPL-3.0 text and publish modified source under the same licence.
- Full credits and trademark notices are in [NOTICE.md](NOTICE.md) and on the website's licence page.
- GCL is not affiliated with, sponsored or endorsed by Mojang Studios, Microsoft, NetEase or their affiliates. Minecraft is a trademark of Mojang Studios. GCL does not ship any game files.