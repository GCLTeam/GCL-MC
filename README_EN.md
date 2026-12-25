<div align="center">
    <img width="92" src="FCL/src/main/res/mipmap-xxxhdpi/ic_launcher.png"></img>
</div>

<h1 align="center">GCL · Graphite Craft Launcher</h1>

<div align="center">

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/GCLTeam/GCL-MC?color=0071e3)](https://github.com/GCLTeam/GCL-MC/releases)
[![Website](https://img.shields.io/badge/website-gclteam.github.io%2FGCL-MC-0071e3)](https://gclteam.github.io/GCL-MC/)

</div>

[简体中文](./README.md) | English

> **GCL (Graphite Craft Launcher)** is a free, open-source launcher for Minecraft: Java Edition on Android, rebuilt on [Fold Craft Launcher](https://github.com/FCL-Team/FoldCraftLauncher) (FCL 1.3.5.3) and released under **GPL-3.0**. Its feature direction and interface design are inspired by [ZalithLauncher](https://github.com/ZalithLauncher) 1 / 2.

## Status (stated honestly)

| Version | Status | Contents |
|---|---|---|
| GCL 1.0.0 | Released | Brand baseline on FCL 1.3.5.3: GCL name, icon, iOS blue palette, application id `com.gcl.launcher`; arm64-v8a, minSdk 28, ~172 MB, 7 loaders, 6 renderers, premium & offline sign-in |
| GCL 1.1.0-alpha | In development | Goals: APK ≤ 90 MB (runtime downloaded on demand), light / dark / auto themes, English & Chinese, Patch Center (signed manifests, rollback), crash self-healing and safe mode, phone ↔ Windows handoff, GCL Desktop (Tauri 2) |
| Website | Live | [gclteam.github.io/GCL-MC](https://gclteam.github.io/GCL-MC/) (GitHub Pages; source in [`website/`](website/)) |
| GCL Desktop | Not started | Windows 10 / 11 x64, planned for 1.1 |

> 1.0.0 is only the brand baseline: the iOS 26 style UI rebuild, Patch Center and desktop app are **not implemented yet**; app screens on the website are design concepts. The site and changelog only list what has shipped.

## Download & verify

- GitHub Releases: <https://github.com/GCLTeam/GCL-MC/releases>
- Doubao share link (the developer has no server; files are provided via Doubao share links — thanks for understanding): <https://aka.doubaocdn.com/s/UpHtJd2MXK>
- QQ Channel: **GCLCRAFT2026** (latest builds mirrored to channel files; feedback welcome)

`GCL-1.0.0-arm64-v8a.apk` (180,427,098 bytes, v3 signature)

```
SHA-256: 9904480c11a2ec5fce186b807db31ee1001fe9b979e040134e311d613762ca8d
Signing certificate SHA-256: 719ad4eb4c344e87f8bffefd73ddb9358d1b8260427a7b6875aee56d4fb3303b
```

Verify with `sha256sum GCL-1.0.0-arm64-v8a.apk` (Linux / macOS) or `certutil -hashfile GCL-1.0.0-arm64-v8a.apk SHA256` (Windows).

## Features (present in the 1.0.0 baseline)

- 7 loaders: Forge, NeoForge, Fabric, Quilt, LiteLoader, OptiFine, Cleanroom
- 6 renderers: Krypton Wrapper, GL4ES, Zink, VirGL, MobileGlues, Freedreno / Panfrost
- Microsoft and offline sign-in; skins, capes, version isolation
- Version management, resource library (mods / modpacks / resource packs / shaders / worlds), custom background and colors, touch controls
- Dark / light follows the system (kept from FCL settings: Appearance → Theme mode)

## Build from source

Requirements: JDK 17, Android SDK (compileSdk 35, build-tools 35), NDK 27.0.12077973, CMake 3.22.1.

```bash
# 1. Prepare signing (never commit it)
cp /path/to/your/gcl-key.jks ../gcl-key.jks
cat > local.properties <<EOF
sdk.dir=/path/to/android-sdk
gcl.pwd=your-keystore-password
EOF

# 2. Build arm64-v8a release
./gradlew assemblerelease -Darch=arm64 --no-daemon
# Output: FCL/build/outputs/apk/release/GCL-release-<version>-arm64-v8a.apk
```

GitHub Actions: pushing a `v*` tag runs [`.github/workflows/gcl-release.yml`](.github/workflows/gcl-release.yml). Configure the repository secrets `GCL_KEYSTORE_BASE64` (`base64 -w0 gcl-key.jks`) and `GCL_KEYSTORE_PASSWORD`; a successful build publishes a Release with the APK and `SHA256SUMS.txt`.

## License & attribution

- Released under the **GNU General Public License v3.0**; full text in [LICENSE](LICENSE).
- When distributing GCL or a derivative, keep original credits, include the GPL-3.0 text and publish modified source under the same license.
- Full credits and trademark notice: [NOTICE.md](NOTICE.md) and the website License page. Upstream FCL history stays in [CHANGELOG.md](CHANGELOG.md); GCL changes are in [GCL-CHANGELOG.md](GCL-CHANGELOG.md).
- Not affiliated with, sponsored or endorsed by Mojang Studios, Microsoft, NetEase or their affiliates. Minecraft is a trademark of Mojang Studios. GCL ships no game files.

## Links

- Website: <https://gclteam.github.io/GCL-MC/>
- Releases: <https://github.com/GCLTeam/GCL-MC/releases>
- Feedback: QQ Channel **GCLCRAFT2026** or [GitHub Issues](https://github.com/GCLTeam/GCL-MC/issues)
- Upstream: [FCL-Team/FoldCraftLauncher](https://github.com/FCL-Team/FoldCraftLauncher)