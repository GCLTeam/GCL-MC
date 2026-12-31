> **版本阶段（2026-12-27 定）**
> - v1.0.0–v1.4.0：Beta 版（内部测试）
> - v1.5.0–v1.8.1：公测版
> - 下一版本原计划 v1.9.0：版本号重置为 **GV1.0**

## [GV1.0.21] - 2027-01-01 · 小补丁

### 新增
- 3D 绘画：皮肤与披风模型表面按 1 个贴图像素划格（空白模板深灰格线，涂色后仍可见）；外观页 3D 预览不带网格

### 清理
- 删除旧 FCL 下载页整包 31 个文件（旧 DownloadUI 与子页 / 安装页 / 整合包 / 模组 / 收藏页），旧入口统一改走 GCL 页面与进度框
- 删除旧 FCL 账号页、控制器页、设置页三整页（26 个源文件 + 28 个仅被其使用的布局）；旧入口统一改走 GCL 深色推入页（账号 / 键位 / 更多系统设置 / 关于），登录弹窗统一为 `GclLoginDialog`
- 主界面页位 10 → 6（去掉旧下载、控制器、设置、账号页位）；整合包任务构造与安装失败弹窗移到 `util/ModpackTaskFactory`、`util/InstallFailureDialog`

### 修复
- 构建号改为 `versionCode = 100020`（首发包误记为 100021，整包重发）
- 修复键位布局页编辑器画布空白（`GclKeyEditorView` 按键子视图改在构造期建立、`onLayout` 按画布宽高定位）
- 修复键位布局页编辑器背景底图不显示（`onMeasure` 未调 `super.onMeasure` 致背景 `ImageView` 量得 0×0，改为显式测量）
- 修复键位布局页按键文字被裁、小键文字换行溢出：按键盒子先 `measure(EXACTLY)` 再 `layout`，文字单行自适配字号（12sp 上限、6sp 下限、放不下按宽度省略）
- 修复键位布局页缩放手柄压住按键文字：手柄 22dp → 16dp、圆角 8dp、负边距 −4dp，文字区右留 8dp 下留 6dp
- 英文词条补齐含变量拼接串：新增模板词条表 `assets/gclui_i18n_en_patterns.tsv`（80 条）与 `GclI18nPatterns` 匹配引擎，`GclText` 精确未命中时按模板回填变量；新增 `GclTextPatternTest`

## [GV1.0] - 2026-12-27 · 正式版（进行中）

> 版本号重置：`versionName = GV1.0`、`versionCode = 100000`；v1.0.0–v1.4.0 为 Beta 版，v1.5.0–v1.8.1 为公测版。

### 新增
- 开屏自检（Terminal 风格，按真实检查项逐条 `[OK]/[WARN]/[FAIL]`，项数不固定，FAIL 可点按去处理）
- 版本设置新增「渲染器」入口：Vulkan 不可用或启动报错时可直接在新设置页切换 OpenGL 系渲染器（D-14）
- 版本详情：资源包 / 光影 / 日志与崩溃报告 改为打开真实目录内容页（新增通用只读目录页）
- 启动前自动备份世界（默认开启）：把带 level.dat 的存档打成 zip 放进实例 `backups/worlds/`，只保留最近 3 份；开关在 设置 → 运行
- 安全模式新增：连续启动崩溃进入安全模式时，不加载任何第三方插件（渲染器 / 驱动），只保留内置项

### 修复
- 运行环境页「进入启动器」按钮在内置运行库齐备后被禁用、点不动（D-12）
- 装完 JRE 25 后「自动选择」仍报「未能找到合适的 Java」：Java 列表改为可重复扫描并即时刷新，缺 release 文件时按目录名兜底（D-15）
- 设置页「我的 → 管理版本」改走新界面版本详情页，不再打开旧 FCL 管理页（D-07）
- 版本详情「占用空间」改为递归全量统计实例目录（D-18）

## [1.8.1] - 2026-12-27 · 公测版

### 修复与加固
- 仓库卫生：移除仓库内遗留的 `key-store.jks` 与 `private_key.pepk` 两个未使用的密钥文件，`.gitignore` 增补 `/key-store.jks`、`/private_key.pepk`（发布签名仍只经 CI Secret `GCL_KEYSTORE_BASE64` 注入；仓库内的 `debug-key.jks` 仅为公开调试签名）
- 目标 SDK：`targetSdk` 34 → 35（compileSdk 仍为 35），跟进新版系统的行为要求
- 安卓新界面英文化：新增运行时词条层 `GclText`（`assets/gclui_i18n_en.tsv`，312 条静态词条中英对照），系统语言非中文时自动替换新界面里的写死中文；含变量的拼接串（76 条）暂保留中文，留待后续版本
- 安装包瘦身：release 的 dex 改为压缩存储（`packaging.dex.useLegacyPackaging = true`），ART 按需解压，行为不变
- 单元测试：新增 `gclui` 词条表回归测试（`GclTextCatalogTest`），安卓发布工作流在出包前先跑 `:FCL:testFordebugUnitTest`
- 下载加速：官网下载卡新增国内加速入口（第三方 GitHub 代理镜像），README 与官网补充说明

## [1.8.0] - 2026-12-26 · 公测版

### 新增
- 安卓端全新界面（薄荷绿 Liquid Glass）：四个标签页（游戏 / 版本 / 站点 / 我的）、推入页与底部启动面板；旧 FCL 页面全部迁入推入页
- 运行环境页：LWJGL / JRE 按需下载与校验；安全模式（崩溃后禁用补丁注入与额外 JVM 参数）
- 外观与贴图 3D 绘画重写（皮肤 / 披风 / 图腾 / 鞘翅 / 潜影盒，画板、旋转、撤销重做）
- 桌面端换壳 Electron 33 重构：启动引擎、外置登录 authlib-injector 注入、永远最新版本存档迁移、补丁中心（Ed25519 验签）、3D 绘画、外观贴图、模组工程
- 补丁中心：`patches/patch.json` Ed25519 签名清单，客户端逐文件 SHA-256 校验、原子替换与回滚
- 版本实例统一数据层（`instances.json`）、文件夹管理、悬浮球（存档状态 / 区块小地图 / 内存）、设置主页、主页卡片直开最近存档
- Windows MSI / 便携 zip 与 macOS DMG（未签名，右键打开）；GCL Lite 32 位包

## [1.7.5] - 2026-12-25 · 公测版

### 修复
- 链接：Horizon 卡片失效抖音短链改回官方站点 playhorizon.dev；Quilt 仓库地址补尾部斜杠；停用读取 FCL 官方 version_map 的旧更新检查（会把用户引去装 FCL），手动检查更新改走 GCL 自己的 GitHub Releases；新增 `_tools/check_links.py` 发布前链接自检
- 手机图标：旧的自适应图标前景是「白底 + 圆角蓝块」整张方图，系统裁切后露白边、双圆角；背景色在 Android 12+ 跟随系统取色。现改为透明底白 G 前景（落在 66dp 安全圈内）＋固定品牌蓝 #0B5CFF；旧式方图标 / 圆形图标全套重导
- 官网图标：补齐 favicon.ico、favicon-16/32、apple-touch-icon 180、icon-192/512 与 site.webmanifest
- 竖屏适配：全部 gclui 页面接入系统栏 / 挖孔 / 手势条内边距，底部至少为悬浮标签栏留出 96dp；主页保留可滚动结构；官网补齐刘海屏安全区、520px 与 360px 小屏断点、下载分段按钮横向滚动
- FCL 文案残留：全部语言 strings 与 legal 共 14 个语言清理 132 处 FCL→GCL；关于页关于文案重写为正式 GCL 介绍，GPL 上游署名保留在关于页与许可页；about_developer 改为 GCL Team
- 按键：返回键改为主页 2 秒内再按一次退出（首次按提示），二级页返回到进入前的标签；标签栏 / 分段控件边缘 18dp 内可命中；软键盘 adjustResize＋搜索框回车收起键盘；按住返回键连发只算一次

## [1.7.0] - 2026-12-25 · 公测版

### 新增
- 版本实例统一数据层（instances.json）：别名、加载器、最近游玩；兼容 1.6 version-alias.json
- 文件夹管理：可改 / 有风险 / 勿动三色标签、备注（备注在前原名在括号）、改名自动记原名、勿动二次确认
- 永远最新版本存档：每次启动检查最新正式版并弹窗；未就绪三选项（等待 / 强制 / 取消）；先备份后移动，成功删备份、失败回滚
- 悬浮球（首次询问、右贴边拖动）：存档状态、区块小地图（解析 region）、游戏运行状态、内存
- 设置主页：分组收纳＋搜索（主页、悬浮球、文件夹与工具、系统）
- 主页卡片直开游戏并加载最近存档（quickPlay）；设置 > 主页 可关

# GCL 更新日志

本文件记录 GCL 自身的变更；上游 Fold Craft Launcher 的历史更新记录保留在 [CHANGELOG.md](CHANGELOG.md)。

## [1.6.0] - 2026-12-25 · 公测版

- **外观与贴图（Android＋桌面端入口）**：新增「外观与贴图」页，支持皮肤 / 图腾 / 披风 / 鞘翅 / 潜影盒五类本地贴图库，内置 16×16 像素画板自绘、SAF 导入图片，图腾/鞘翅/潜影盒可生成 `GCL-Look.zip` 资源包
- **版本与模组**：本地版本可设显示别名（原名保留）、一键设为当前版本；自动识别 Forge / Fabric / Quilt / NeoForge；内置模组工程生成器（名称、版本号、介绍自定义，已有工程覆盖）
- **全版本列表**：Mojang 全量版本清单（正式 / 快照 / 远古），搜索与类型筛选，缓存离线可看；点条目进入现有安装页；Horizon 仅作外部项目卡片
- **更新检查**：启动时读取缓存并在主页横幅提示 GCL 新版本（GitHub Releases），可点进下载页
- **桌面端工具页**：更新检查、全版本列表、版本别名、模组工程文本生成
- **修复**：主界面页面适配器数量改为实际页面数（与新增页面一致）

## [1.4.0] - 2026-12-20 · Beta 版

- **修复账号页崩溃**：账号页不再把 `LinearLayout` 强转为 `LinearLayoutCompat`，并加入样式容错与图标 tint 类型判断
- **竖屏与横屏自适应**：启动页、运行环境页、主界面、补丁中心、Web 页、崩溃页、文件浏览器支持 `sensor` 旋转；游戏内保持横屏
- **全面屏适配**：底部胶囊 tab 在大屏/横屏下居中并限制最大宽度 520dp；主界面为手势导航栏预留底部安全区
- **首页快捷入口**：新增「运行环境」「补丁中心」两个胶囊按钮
- **模拟器实测修复**：运行环境页加入 ScrollView，横屏/小高度设备可滚动到底部安装按钮；浅色模式下设置页顶部标签改用 GCL 主题对比色；远程运行环境（LWJGL 3.3.3 / JRE 8/17/25）改为单行按需点击下载，不再随首次安装自动打包下载
- **Desktop MSI 实测构建**：GitHub Actions `GCL Desktop MSI` 成功产出 `GCL-Desktop-1.3.0-x64.msi`（2,809,856 字节）与 `SHA256SUMS-desktop.txt`
- 版本号：versionCode 14000 / versionName 1.4.0；官网中文与英文全站切换 1.4.0 下载链接与 SHA-256（官方 APK 93,920,157 字节，`ebc615e5d15f1ae5e8303c73dceee605eaf266ae68ecd025ee0b5101c526b5db`）

## [1.3.0] - 2026-12-20 · Beta 版

- **界面重写（iOS 26 深色玻璃，V6 概念稿）**：启动页、运行环境页、主界面、版本列表、设置页四 tab、JVM 崩溃页统一为石墨黑底 + 蓝色渐变主卡 + 底部悬浮胶囊四 tab；使用 FCL 自研 view 体系与自绘 `GclBackgroundView` / `GclTabBar` / `GclSegmentedView`，不引入 Compose
- **补丁中心**：`patches/patch.json` 采用 Ed25519 签名清单（`jvm-ipv4-prefer`、`zh-strings-overlay`），客户端内置公钥验签，逐文件校验 SHA-256 与大小；暂存 → 备份 → 原子替换 → 复核，失败自动回滚；设置页新增「补丁中心」入口；安全模式启用时自动禁用补丁注入（JVM 参数不追加）
- **配置导出 / 导入**：设置页通过系统文件选择器（SAF）导出、导入 `gcl-config.json`，字段 `version / account_name / java_path / game_dir / renderer / theme / language`，与 GCL Desktop 对齐
- **GCL Desktop MSI**：新增 `.github/workflows/gcl-desktop-msi.yml`，在 windows-latest 上构建 Tauri 2 MSI 并随 Release 发布；Desktop 版本升至 1.3.0
- 版本号：versionCode 13000 / versionName 1.3.0；官网中文与英文全站切换 1.3.0 下载链接与 SHA-256；`patches.html` / `en/patches.html` 实时读取 `patches/patch.json`

## [1.0.0] - 2026-12-19 · Beta 版

基于 Fold Craft Launcher 1.3.5.3 的品牌基线（arm64-v8a，minSdk 28，targetSdk 34，约 172 MB / 180,427,098 字节，v3 签名）。

- 应用名 **GCL**，包名 `com.gcl.launcher`，版本 1.0.0（versionCode 10000）
- 新图标（自适应图标，全密度）
- 配色改为 iOS 蓝：`#007AFF` / 深色 `#0A84FF`，背景 `#F2F2F7` / 深色 `#000000`，卡片 `#FFFFFF` / `#1C1C1E`
- 启动页欢迎语、存储权限说明改为 GCL 文案（中文）
- 保留 FCL 的全部功能：7 种加载器、6 种渲染器、正版与离线登录、版本隔离、资源库、触控布局、多人联机组件

**已知问题 / 尚未实现**：界面仍为 FCL 原版布局，未实现 iOS 26 风格重做；未做浅色专用界面；APK 体积 172 MB，未达 1.1 的 ≤ 90 MB 目标。

## [1.1.0-alpha] - 计划中（尚未开始编码）

- APK ≤ 90 MB：运行环境（JRE）改为首次启动按需下载，或提供离线包
- 浅色 / 深色 / 自动主题，界面按 iOS 26 风格重做
- 中英双语界面
- 补丁中心：`patch.json` 签名清单、Ed25519 验签、失败自动回滚、安全模式
- 崩溃自愈与崩溃报告
- 手机 ↔ Windows 配置交接
- GCL Desktop：Windows 10 / 11 x64（Tauri 2）

## 官网

- v1.2（2026-12-20）：接入 GitHub 仓库 `GCLTeam/GCL-MC` 与 Releases 入口；源码与许可页链接；GitHub Pages 托管
- v1.1（2026-12-20）：修复失效入口；加入豆包分享链接说明；新增更新日志、贡献指南与英文 6 页；附 LICENSE 与 NOTICE
- v1.0（2026-12-20）：多页静态站（概览 / 下载 / 补丁中心 / 开源许可）