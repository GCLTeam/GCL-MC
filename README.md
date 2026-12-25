<div align="center">
    <img width="92" src="FCL/src/main/res/mipmap-xxxhdpi/ic_launcher.png"></img>
</div>

<h1 align="center">GCL · Graphite Craft Launcher</h1>

<div align="center">

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/GCLTeam/GCL-MC?color=0071e3)](https://github.com/GCLTeam/GCL-MC/releases)
[![Website](https://img.shields.io/badge/website-gclteam.github.io%2FGCL-MC-0071e3)](https://gclteam.github.io/GCL-MC/)

</div>

简体中文 | [English](./README_EN.md)

> **GCL（Graphite Craft Launcher）** 是免费、开源的 Minecraft: Java 版安卓启动器，基于 [Fold Craft Launcher](https://github.com/FCL-Team/FoldCraftLauncher)（FCL 1.3.5.3）重构，以 **GPL-3.0** 发布。界面参考 [ZalithLauncher](https://github.com/ZalithLauncher) 1 / 2 的功能与设计思路。

## 当前状态（如实说明）

| 版本 | 状态 | 内容 |
|---|---|---|
| GCL 1.0.0 | 已发布 | 基于 FCL 1.3.5.3 的基线：GCL 名称、图标、iOS 蓝配色、包名 `com.gcl.launcher`；arm64-v8a，minSdk 28，约 172 MB，7 种加载器、6 种渲染器、正版与离线登录 |
| GCL 1.4.0 | 已发布 | 修复账号页崩溃；启动器界面支持竖屏/横屏自适应（游戏保持横屏）；底部 tab 宽屏居中限宽并适配手势导航安全区；首页新增「运行环境」「补丁中心」快捷入口 |
| GCL 1.3.0 | 已发布 | iOS 26 深色玻璃界面重写（启动页、运行环境页、主界面、版本列表、设置页四 tab、崩溃页，仅用 FCL 自研 view）；补丁中心（Ed25519 验签、SHA-256 校验、事务写入与失败回滚、安全模式禁用注入）；SAF 导出 / 导入 `gcl-config.json`；GCL Desktop MSI CI |
| GCL 1.2.0 | 已发布 | 运行环境按需下载（JRE 8/17/25、LWJGL 3.3.3）、崩溃自愈 / 安全模式、crash-report.zip |
| GCL 1.1.0 | 已发布 | APK 压到 89.4 MiB：仅内置 JRE 21；浅 / 深 / 自动主题与中英双语；GCL Desktop（Tauri 2）源码骨架 |
| 官网 | 已上线 | [gclteam.github.io/GCL-MC](https://gclteam.github.io/GCL-MC/)（GitHub Pages，源码在 [`website/`](website/)） |
| GCL Desktop | 未开始 | Windows 10 / 11 x64，随 1.1 规划 |

> 1.0.0 只是品牌基线，**还没有实现** iOS 26 风格界面重做、补丁中心、桌面端；官网中的界面图为设计概念稿。网站与更新日志只写已交付的内容。

## 下载与校验

- GitHub Releases：<https://github.com/GCLTeam/GCL-MC/releases>
- 豆包分享链接（开发者没有自己的服务器，文件通过豆包分享链接提供，请用户不要介意）：<https://aka.doubaocdn.com/s/UpHtJd2MXK>
- QQ 频道：**GCLCRAFT2026**（群文件同步最新版，问题反馈也在这里）

`GCL-1.0.0-arm64-v8a.apk`（180,427,098 字节，v3 签名）

```
SHA-256: 9904480c11a2ec5fce186b807db31ee1001fe9b979e040134e311d613762ca8d
签名证书 SHA-256: 719ad4eb4c344e87f8bffefd73ddb9358d1b8260427a7b6875aee56d4fb3303b
```

校验命令：Linux / macOS `sha256sum GCL-1.0.0-arm64-v8a.apk`；Windows `certutil -hashfile GCL-1.0.0-arm64-v8a.apk SHA256`。

## 特性（1.0.0 基线已具备）

- 7 种加载器：Forge、NeoForge、Fabric、Quilt、LiteLoader、OptiFine、Cleanroom
- 6 种渲染器：Krypton Wrapper、GL4ES、Zink、VirGL、MobileGlues、Freedreno / Panfrost
- 正版（Microsoft）与离线登录；皮肤、披风、版本隔离
- 版本管理、资源库（Mod / 整合包 / 资源包 / 光影 / 存档）、自定义背景与配色、触控布局
- 深色 / 浅色跟随系统（沿用 FCL 设置项：外观 → 主题模式）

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
./gradlew assemblerelease -Darch=arm64 --no-daemon
# 产物：FCL/build/outputs/apk/release/GCL-release-<版本>-arm64-v8a.apk
```

GitHub Actions：推送 `v*` 标签触发 [`.github/workflows/gcl-release.yml`](.github/workflows/gcl-release.yml)，需要在本仓库 Secrets 中配置 `GCL_KEYSTORE_BASE64`（`base64 -w0 gcl-key.jks`）与 `GCL_KEYSTORE_PASSWORD`，构建完成后自动发布 Release 并附 `SHA256SUMS.txt`。

## 开源许可与署名

- 本仓库以 **GNU General Public License v3.0** 发布，全文见 [LICENSE](LICENSE)。
- 衍生分发须保留原作者署名、附上 GPL-3.0 全文，并以同一协议公开修改后的源码。
- 完整鸣谢与商标声明见 [NOTICE.md](NOTICE.md) 与官网「开源许可」页；FCL 原有更新记录保留在 [CHANGELOG.md](CHANGELOG.md)，GCL 自身变更见 [GCL-CHANGELOG.md](GCL-CHANGELOG.md)。
- 与 Mojang Studios、Microsoft、网易及其关联公司无从属、赞助或认可关系；Minecraft 是 Mojang Studios 的商标。本启动器不附带任何游戏文件。

## 链接

- 官网：<https://gclteam.github.io/GCL-MC/>
- Releases：<https://github.com/GCLTeam/GCL-MC/releases>
- 问题反馈：QQ 频道 **GCLCRAFT2026** 或 [GitHub Issues](https://github.com/GCLTeam/GCL-MC/issues)
- 上游项目：[FCL-Team/FoldCraftLauncher](https://github.com/FCL-Team/FoldCraftLauncher)