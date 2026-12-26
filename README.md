<div align="center">
    <img width="92" src="FCL/src/main/res/mipmap-xxxhdpi/ic_launcher.png"></img>
</div>

<h1 align="center">GCL · Graphite Craft Launcher</h1>

<div align="center">

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/GCLTeam/GCL-MC?color=3DDC97)](https://github.com/GCLTeam/GCL-MC/releases)
[![Website](https://img.shields.io/badge/website-gclteam.github.io%2FGCL-MC-3DDC97)](https://gclteam.github.io/GCL-MC/)

</div>

简体中文 | [English](./README_EN.md)

> **GCL（Graphite Craft Launcher）** 是免费开源的 Minecraft: Java 版启动器，基于 [Fold Craft Launcher](https://github.com/FCL-Team/FoldCraftLauncher)（FCL 1.3.5.3）重构，以 **GPL-3.0** 发布，支持 Android、Windows 与 macOS（arm64）。

## 当前版本

最新正式版 **1.8.0（18000）**：Android 端全新界面（薄荷绿 Liquid Glass，四个标签页＋推入页＋启动面板）、运行环境页与安全模式；桌面端改为 Electron 33 重构版（游戏／版本／站点／我的）。

| 版本 | 状态 | 内容 |
|---|---|---|
| 1.8.0 | 最新正式版 | 全新界面（四个标签页、推入页、启动面板）；运行环境页与安全模式；桌面端 Electron 重构（启动引擎、外置登录 authlib-injector、永远最新版本存档迁移、补丁中心 Ed25519 验签）；旧 FCL 页全部迁入推入页 |
| 1.7.5 | 已发布 | 返回键改为再按一次退出；全部页面适配竖屏、挖孔与手势条；新品牌图标；清理界面旧名与失效链接 |
| 1.7.0 | 已发布 | 统一版本数据层；文件夹管理（改名记原名、勿动二次确认）；永远最新版本存档（备份后迁移）；悬浮球；设置主页；主页卡片直开最近存档 |
| 1.6.0 | 已发布 | 外观与贴图（皮肤、图腾、披风、鞘翅、潜影盒）；版本别名与模组工程生成；全版本列表；更新检查 |
| 1.5.0 | 已发布 | 首个公开版本：7 种加载器、6 种渲染器、正版与离线登录、版本隔离、资源库、触控布局 |
| 1.0.0 | 已发布 | 基于 FCL 1.3.5.3 的品牌基线，包名 `com.gcl.launcher` |

完整变更见 [GCL-CHANGELOG.md](GCL-CHANGELOG.md)，上游 FCL 的历史记录保留在 [CHANGELOG.md](CHANGELOG.md)。

## 下载与校验

- GitHub Releases：<https://github.com/GCLTeam/GCL-MC/releases>
- 官网：<https://gclteam.github.io/GCL-MC/>（下载按钮直达对应 Release 附件）
- QQ 频道：**GCLCRAFT2026**（同步最新版安装包，问题反馈也在这里）

| 平台 | 文件 | 说明 |
|---|---|---|
| Android 9+（64 位） | `GCL-1.8.0-arm64-v8a.apk` | 普通下载，约 90.6 MiB |
| Android 9+（32 位） | `GCL-Lite-1.8.0-armeabi-v7a.apk` | GCL Lite，32 位旧机型专用，约 86.9 MiB |
| Windows 10 / 11 x64 | `GCL-Desktop-1.8.0-x64.msi` | Electron 33 桌面端，约 87.8 MiB；另有 `GCL-Desktop-1.8.0-x64-portable.zip` 便携版 |
| macOS 11+（Apple 芯片） | `GCL-Desktop-1.8.0-arm64.dmg` | 未签名，首次打开请右键「打开」 |

每个 Release 附 `SHA256SUMS.txt`（桌面、Lite、macOS、便携版另有各自的 `SHA256SUMS-*.txt`）。校验命令：Linux / macOS 用 `sha256sum <文件>`，Windows 用 `certutil -hashfile <文件> SHA256`。安装包请以 GitHub Releases 与官网公布的 SHA-256 为准。

## 功能

- 加载器：Forge、NeoForge、Fabric、Quilt、LiteLoader、OptiFine、Cleanroom
- 渲染器：Krypton Wrapper、GL4ES、Zink、VirGL、MobileGlues、Freedreno / Panfrost
- 账户：Microsoft 正版登录与离线登录；皮肤、披风、版本隔离
- 资源库：Mod、整合包、资源包、光影、存档；自定义背景与配色；触控布局与手柄映射
- 1.6 起：外观与贴图编辑（含 16×16 像素画板）、版本别名、模组工程生成、全版本列表、更新检查
- 1.7 起：文件夹管理、永远最新版本存档、悬浮球、设置主页、主页卡片直开最近存档
- 1.8 起：全新界面与启动面板、运行环境页（按需下载 LWJGL 与 JRE）、安全模式；桌面端支持 Microsoft 正版与离线登录、外置登录（authlib-injector 自动注入）、补丁中心、永远最新版本存档迁移

## 自行构建

要求：JDK 17、Android SDK（compileSdk 35、build-tools 35）、NDK 27.0.12077973、CMake 3.22.1。

```bash
# 1. 准备签名（不要提交到仓库）
cp /path/to/your/gcl-key.jks ../gcl-key.jks
cat > local.properties <<EOF
sdk.dir=/path/to/android-sdk
gcl.pwd=你的密钥库密码
EOF

# 2. 构建 arm64-v8a release
./gradlew assembleRelease -Darch=arm64 --no-daemon
# 产物：FCL/build/outputs/apk/release/GCL-release-<版本>-arm64-v8a.apk
```

桌面端（`desktop/`，Electron 33，零第三方运行时依赖）：在 `desktop/` 下 `npm start` 运行、`npm test` 跑单测。

GitHub Actions：推送 `v*` 标签触发 [`.github/workflows/gcl-release.yml`](.github/workflows/gcl-release.yml)，需要在本仓库 Secrets 中配置 `GCL_KEYSTORE_BASE64`（`base64 -w0 gcl-key.jks`）与 `GCL_KEYSTORE_PASSWORD`，构建完成后自动发布 Release 并附 `SHA256SUMS.txt`。

## 开源许可与署名

- 本仓库以 **GNU General Public License v3.0** 发布，全文见 [LICENSE](LICENSE)。
- 衍生分发须保留原作者署名、附上 GPL-3.0 全文，并以同一协议公开修改后的源码。
- 完整鸣谢与商标声明见 [NOTICE.md](NOTICE.md) 与官网「开源许可」页。
- 与 Mojang Studios、Microsoft、网易及其关联公司无从属、赞助或认可关系；Minecraft 是 Mojang Studios 的商标。本启动器不附带任何游戏文件。