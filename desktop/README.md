# GCL Desktop（Tauri 2 桌面端，v1.5.0）

Windows 10/11 x64 桌面端骨架，与 Android 端通过 `gcl-config.json` 共享账号名、游戏目录、Java 路径、渲染器、主题与语言设置。

## 目录
- `src/` — 单文件 HTML/CSS/JS 界面，macOS 26 风格（游戏 / 版本 / 站点 / 设置，浅深主题可切换）
- `src-tauri/` — Rust + Tauri 2 壳，提供 `config_export` / `config_import` / `read_config` 命令

## 本地构建（需要 Node 20+、Rust stable、Windows WebView2）
```bash
npm install
npm run tauri build
```
产物：`src-tauri/target/release/bundle/msi/GCL Desktop_1.5.0_x64_en-US.msi`（需在 Windows 上构建，CI 工作流 `.github/workflows/gcl-desktop-msi.yml` 在 windows-latest 上构建 MSI 并随 GitHub Release 发布）。
