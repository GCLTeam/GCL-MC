# GV1.0 缺陷修复记录（云手机 1.8.1 基线走查 → 代码修复）

更新：2026-12-27

依据：`F:\GCL\_docs\v1.8\evidence\云手机GV1.0基线-2026-12-27\缺陷记录.md`（D-01～D-19）。
本文件只记「代码已确认根因并已改」的条目，未改的照实列在末尾。

## 一、本轮已修（main `5dfb4a2`，CI 52036042654 Unit tests ✓ / Build APK ✓）

| 缺陷 | 根因（读源码确认） | 改法 |
|---|---|---|
| D-12 运行环境「进入启动器」点了没反应 | `RuntimeFragment.refreshRows()` 写成 `installButton.isEnabled = hasMissing || installing`，内置已齐（hasMissing=false）且没在装（installing=false）时按钮被**禁用** | 改为 `isEnabled = !installing`，安装中半透明；点「进入启动器」先 `JavaManager.refresh()` 再返回 |
| D-15 装完 JRE 25，「自动选择」仍报「未能找到合适的 Java」 | ① `JavaManager.init()` 只在启动扫一次且每次都 `add("Auto")`，装完 JRE 不重扫；② `addToJavaVersion()` 必须有 `release` 文件才收，远程 zip 解压后可能没有 | `init()` 先清空列表再扫（可重复调用）；新增 `refresh()`；`release` 缺失时按目录名兜底（jre8→1.8、jre17→17、jre25→25）；运行环境页装完/进入前调用 `refresh()`，并补 `onResume` 重新探测已装状态 |
| D-14 警告让「切 OpenGL/MobileGlues」但新设置页没有渲染器入口 | `GclSettingsPage` 的「运行」组只有版本隔离/内存，没有渲染器行 | 新增「渲染器」行，单选对话框列出 `RendererManager.rendererList`，写入当前版本 `VersionSetting.renderer`（走 setter 会触发保存） |
| D-17 详情页「资源包」「光影」点了没反应 | 代码只弹 toast（`GclRouter.toast("资源包：N 个")`） | 新增 `GclFilesPage`（通用目录内容推入页，只读列出）；资源包→`实例目录/resourcepacks`，光影→`实例目录/shaderpacks` |
| D-16 详情页「日志与崩溃报告」打开的是文件夹管理 | 行点击写死 `activity.openFolders()` | 改为 `GclFilesPage` 打开真实日志目录：实例 `logs/` 有内容用实例，否则用 `FCLPath.LOG_DIR` |
| D-18 详情页「占用空间 40 MB」和文件夹管理看到的差很多 | `dirSizeMb()` 只 `maxDepth(3)` 统计，且只算实例目录 | 去掉深度限制递归全量统计实例目录 |
| D-07 我的→管理版本打开旧 FCL 版本管理页 | `GclMeUI` 行点击调 `main()?.openManage(selectedId)`（旧 ManageUI） | 改走新界面 `GclRouter.openDetail(selectedId)`；未选版本时 toast 提示 |

## 二、未修（照实列，后续批次）

| 缺陷 | 说明 |
|---|---|
| D-01 版本页分段选中白字白底 | 本轮读码 `GclSegmented` 已是白底黑字，未见白字白底来源，需 1.8.1 截图重新对照定位（可能已随其他改动消失） |
| D-02 五步进度未装先勾「启动游戏进程」 | 属启动面板（GclLaunchSheet）进度项口径，未动 |
| D-03 / D-04 / D-05 安装落旧 FCL 页、旧白弹窗、下载速度/进度回退 | 旧下载/安装链路整条迁移，属 B2 大项，未动 |
| D-06 首页「继续游玩」标题与我的页末尾被页签栏压住 | 未复现，需真机截图再定 |
| D-08 旧页返回首页黑屏 | 未能从源码定位（非确定性），未动 |
| D-09 子页顶部标题重叠 | 未定位 |
| D-10 旧启动弹窗按钮截断 | 旧页未迁 |
| D-11 JRE 解压阶段仍显示「下载中」 | `RuntimeUtils.installJavaRemote` 解压阶段没发阶段回调，未动 |
| D-13 运行环境返回直接跳回「我的」 | `RuntimeActivity.finish()` 回 MainActivity 原页，未见源码原因，未动 |
| D-19 进游戏出全景不出主菜单 UI/进不了世界 | 需真机/云手机用新包复验（先把 D-14/D-15 的渲染器与 Java 修好再验），不能靠读码断言 |

## 三、验证

- 本地 vm 无 Android SDK / 无 KVM，不能本机编译；本轮靠 GitHub Actions `gcl-release.yml`（workflow_dispatch）跑单测与 arm64 release 构建。
- 运行 52036042654（main `5dfb4a2`）：**completed success**（Unit tests ✓、Build arm64-v8a release APK ✓）。
- 云手机复验（装新包重走固定 10 步）尚未做。
## 四、第二批（main `e658cef`，CI 52037334225 success）

- 版本号：`FCL/build.gradle.kts` → `versionName = "GV1.0"`、`versionCode = 100000`；
- 启动前自动备份世界：新增 `com.tungsten.fcl.util.WorldBackup`（saves 打包 zip 到 `实例/backups/worlds/`，保留最近 3 份），`LauncherHelper.launch0()` 在 `startGame` 前调用，设置 → 运行 新增开关，默认开；
- 安全模式禁第三方插件：`AbstractPlugin.init()` 在 `CrashGuard.isSafeMode(context)` 为真时跳过 `PluginManager.enabledApps` 的解析（渲染器/驱动插件都不加载）；
- 发布工作流支持 `gv*` 标签（`gcl-release.yml`），新增 `docs/releases/gv1.0.md`；`GCL-CHANGELOG.md` 增加 GV1.0 条目；
- 未做：tag `gv1.0` 未打、Release 未发（待云手机用新包复验后由 S 拍板）。
