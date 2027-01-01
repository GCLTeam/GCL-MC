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

安卓端最新版 **GV1.0.23（100023）**：「我的 → 建筑列表 → 在线建筑库」接入 **GCL 开源结构库**（29 条开源结构，读取官网 `buildings/index.json`，确认后下载到本机建筑库并按分类归档，写入前校验 SHA-256；直连失败依次走 raw、ghproxy、gh-proxy、jsDelivr 镜像）。电脑端最新为 **1.8.2**（「我的」页同步加入建筑列表）。

| 版本 | 平台 | 状态 | 内容 |
|---|---|---|---|
| GV1.0.23 | Android | 最新（100023） | 在线建筑库：GCL 开源结构库 29 条（`Schem-at/Nucleation` MIT 25 条、`OpenBagTwo/Schematics` AGPL-3.0 4 条），下载校验 SHA-256、按分类落盘、直连 + 镜像回退；修正首发包下载地址（`files/` 前缀、空格编码、镜像走 raw / jsDelivr） |
| 1.8.2 | 桌面端 | 最新 | 「我的」页加入建筑列表（导入 / 刷新 / 删除本机结构文件）；随附 Windows MSI、便携 zip 与 macOS arm64 DMG（未签名） |
| GV1.0.22 | Android | 已发布 | 修复检查更新误报（比较版本号前剥离 GV / v 前缀）；更新弹窗改应用内下载 APK 并调起安装器；新增「建筑列表」内置页 |
| GV1.0.21 | Android | 已发布 | 3D 绘画像素网格（皮肤 64×64、披风 64×32）；清理旧 FCL 下载 / 账号 / 控制器 / 设置四套旧界面；补齐英文拼接词条 |
| GV1.0.2 | Android | 已发布 | 底栏改五栏，新增独立「下载」页（Modrinth + CurseForge 双源）；3D 预览卡与 3D 绘画页重写；首页顶部大图自定义；首启协议页与弹窗统一深色风 |
| GV1.0.1 | Android | 已发布 | 应用内下载中心、模组搜索与检查更新、下载任务队列、整合包导入、界面缩放六档、插件管理、联机方式切换、键位布局导入 |
| GV1.0 | Android | 已发布 | 版本号重置后首个正式版：开屏自检、渲染器切换入口、存档自动备份、安全模式、目录内容页等 |
| 1.8.1 及更早 | Android / 桌面端 | 已归档 | 公测版（1.5.0 起公开，1.8.1 为最后一个公测版） |

版本阶段：v1.0.0–v1.4.0 为 **Beta 版**（内部测试）；v1.5.0–v1.8.1 为 **公测版**；自 **GV1.0** 起版本号重置，小补丁在原版本号后顺延（GV1.0.1 → GV1.0.2 → GV1.0.21 → GV1.0.22 → GV1.0.23），不另起 GV1.0.3 这类新小版本。

完整变更见 [GCL-CHANGELOG.md](GCL-CHANGELOG.md)，上游 FCL 的历史记录保留在 [CHANGELOG.md](CHANGELOG.md)。

## 下载与校验

- GitHub Releases：<https://github.com/GCLTeam/GCL-MC/releases>
- 官网：<https://gclteam.github.io/GCL-MC/>（下载按钮直达对应 Release 附件）
- 开源结构库：<https://gclteam.github.io/GCL-MC/buildings/>（应用内「在线建筑库」的数据源：`index.json`、29 个结构文件与整包 `GCL-OpenStructures-1.0.zip`）
- QQ 频道：**GCLCRAFT2026**（同步最新版安装包，问题反馈也在这里）
- 国内加速：官网下载卡与弹窗提供第三方 GitHub 代理镜像入口（如 `ghproxy.net`、`gh-proxy.com` 前缀拼接 Release 直链）。镜像为非官方通道，可达性随时间变化，下载后请以 `SHA256SUMS.txt` 核对为准。

| 平台 | 文件 | 说明 |
|---|---|---|
| Android 9+（64 位） | `GCL-GV1.0.23-arm64-v8a.apk` | 最新版，约 78.3 MiB；SHA-256 见 Release 的 `SHA256SUMS.txt` |
| Windows 10 / 11 x64 | `GCL-Desktop-1.8.2-x64.msi` | Electron 33 桌面端，约 87.8 MiB；另有 `GCL-Desktop-1.8.2-x64-portable.zip` 便携版，约 113 MiB |
| macOS 11+（Apple 芯片） | `GCL-Desktop-1.8.2-arm64.dmg` | 未签名，首次打开请右键「打开」；约 93.7 MiB |
| Android 9+（32 位） | `GCL-Lite-1.8.1-armeabi-v7a.apk` | GCL Lite，32 位旧机型专用，约 74.3 MiB；GV1.0 系列暂未随版发布 32 位包，仍为公测版 1.8.1 |
| 旧版归档 | `GCL-1.8.1-arm64-v8a.apk`、`GCL-Desktop-1.8.1-*` 等 | 在 GitHub Releases 历史 tag 中查看 |

每个 Release 附 `SHA256SUMS.txt`（桌面、macOS、便携版另有各自的 `SHA256SUMS-*.txt`）。校验命令：Linux / macOS 用 `sha256sum <文件>`，Windows 用 `certutil -hashfile <文件> SHA256`。安装包请以 GitHub Releases 与官网公布的 SHA-256 为准。

## 功能

- 加载器：Forge、NeoForge、Fabric、Quilt、LiteLoader、OptiFine、Cleanroom
- 渲染器：Krypton Wrapper、GL4ES、Zink、VirGL、MobileGlues、Freedreno / Panfrost
- 账户：Microsoft 正版登录与离线登录；皮肤、披风、版本隔离
- 资源库：Mod、整合包、资源包、光影、存档；自定义背景与配色；触控布局与手柄映射
- 1.6 起：外观与贴图编辑（含 16×16 像素画板）、版本别名、模组工程生成、全版本列表、更新检查
- 1.7 起：文件夹管理、永远最新版本存档、悬浮球、设置主页、主页卡片直开最近存档
- 1.8 起：全新界面与启动面板、运行环境页（按需下载 LWJGL 与 JRE）、安全模式；桌面端支持 Microsoft 正版与离线登录、外置登录（authlib-injector 自动注入）、补丁中心、永远最新版本存档迁移
- GV1.0 起：底栏五栏（游戏 / 版本 / 下载 / 联机 / 我的）与独立「下载」页（Modrinth 与 CurseForge 双源）；3D 预览卡与 3D 绘画像素网格；建筑列表与在线建筑库（GCL 开源结构库 29 条，下载校验 SHA-256）；应用内更新下载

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

GitHub Actions：

- 安卓：推送 `gv*` 标签触发 [`.github/workflows/gcl-release.yml`](.github/workflows/gcl-release.yml)，出 arm64-v8a APK 并自动发布 Release（正文取 `docs/releases/<tag>.md`，没有则自动生成）。也可在 Actions 页面手动运行，`arch` 可选 `arm64 / x86_64 / arm / x86 / all`；手动运行的包只作为构建产物，不发 Release（`x86_64` 供模拟器测试）。需要在本仓库 Secrets 中配置 `GCL_KEYSTORE_BASE64`（`base64 -w0 gcl-key.jks`）与 `GCL_KEYSTORE_PASSWORD`。
- 桌面端：推送 `v*` 标签触发 [`.github/workflows/gcl-desktop-msi.yml`](.github/workflows/gcl-desktop-msi.yml)，产出 Windows MSI、便携 zip 与 macOS arm64 DMG。

## 开源许可与署名

- 本仓库以 **GNU General Public License v3.0** 发布，全文见 [LICENSE](LICENSE)。
- 衍生分发须保留原作者署名、附上 GPL-3.0 全文，并以同一协议公开修改后的源码。
- 完整鸣谢与商标声明见 [NOTICE.md](NOTICE.md) 与官网「开源许可」页。
- 与 Mojang Studios、Microsoft、网易及其关联公司无从属、赞助或认可关系；Minecraft 是 Mojang Studios 的商标。本启动器不附带任何游戏文件。