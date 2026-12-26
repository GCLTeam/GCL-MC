# GCL Desktop（Electron 桌面端，v1.8.0）

Windows 10/11 x64 与 macOS（arm64）桌面端，与 Android 端通过 `gcl-config.json` 共享账号名、游戏目录、Java 路径、内存、JVM 参数、下载源、版本隔离、语言与别名设置（U7 起 version 恒为 `1.8.0`，导出/导入往返恒等）。

## 目录（期 F 重构后）
- `electron/main.js` — Electron 主进程：开窗口 + IPC 路由（`模块.函数` 通道）+ 外部链接交系统浏览器
- `electron/preload.js` — contextBridge：`window.gcl.invoke / on`
- `electron/engine.js` — 纯 Node 引擎（零三方依赖）：文件工具（带删除保护）、zip 读写、Minecraft 版本继承/规则/参数替换、离线 UUID（MD5 v3，与 Android `UUID.nameUUIDFromBytes` 一致）、原生库解压缓存、启动计划缓存、Java 检测、实例信息、启动状态机/崩溃自愈
- `electron/net.js` — 网络层（Node 22 自带 fetch）：Mojang 清单/版本安装（sha1 校验 + BMCLAPI 镜像兜底 + 并发池）、Fabric 加载器、.mrpack 整合包、Modrinth 公开接口、微软设备码登录、外观贴图库与资源包生成、GclConfig 单源
- `renderer/` — 界面（原生 DOM/ES，无框架）：`index.html` / `style.css`（深色 + 薄荷绿，与手机端 gclui v17 同套）/ `i18n.js`（zh_CN·zh_TW·en_US）/ `sites.js`（9 站）/ `paint.js`（Canvas 2D 自绘 3D 绘画，五类贴图）/ `app.js`（四 Tab：游戏 / 版本 / 站点 / 我的）
- `tests/` — `node --test` 单测 15 条 + 属性测试 12 条（规则 15）
- `src/`、`src-tauri/` — 旧 Tauri 2 版（v1.5.0，**已停用，待 S 批准后删除**；见 `_docs/v1.8/期F-可删清单-2026-12-26.md`）

## 本地运行 / 测试
```bash
npm install          # 只装 devDependencies：electron、electron-builder
npm start            # Electron 窗口
npm test             # 引擎 + 属性测试（不需要 Electron、不需要网络）
node ../../_tools/bench_desktop.js   # 规则 13 基准（计划构建 旧 vs 新）
```

## 打包（CI：`.github/workflows/gcl-desktop-msi.yml`）
- Windows MSI：`npm run dist:win` → `dist-electron/GCL-Desktop-1.8.0-x64.msi`
- Windows 便携：`npm run dist:portable` → `dist-electron/win-unpacked`（CI 再压缩为 `GCL-Desktop-1.8.0-x64-portable.zip`）
- macOS DMG：`npm run dist:mac` → `dist-electron/GCL-Desktop-1.8.0-arm64.dmg`

## 与手机端的功能对照
见 `_docs/v1.8/期F-任务5-实施与测试报告-2026-12-26.md` 第 3 节「电脑端补手机功能逐项对照表」。