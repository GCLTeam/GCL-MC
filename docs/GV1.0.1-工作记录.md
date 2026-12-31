# GCL GV1.0.1 工作记录（2026-12-31）

## 口径

按用户手写计划 P60/P61 与 28 道选择题答复执行；STYLE-LOCK 见会话目录 `STYLE-LOCK.md`。

## 已提交代码

| 提交 | 内容 |
|---|---|
| `1a0c0bb` | 上游 FCL 1.3.5.4/1.3.5.5 修复合入（模组搜索增强、native 致命错误转发、下载页分页修复、LogWindow 重写、`MainActivity` 退出改 `finishAffinity()` 等）；下载中心重写（GclSitesUI：搜索 + 四类 + Modrinth/CurseForge 双源 + MC 百科中文补全 + 版本选择 + 选实例 + 入队，站点卡保留下方，右上角任务入口）；新增下载任务页 GclDownloadsPage（「我的」页同步加一行入口）；模组页搜索 + 长按删除；外观页 UI 缩放六档（UiScale）；首页轮播圆点固定槽位居中 + 单页不显示 |
| `f0ab1d0` | 下载中心加「导入整合包文件（.mrpack / .zip）一键建实例」（MainActivity SAF 选择 → ModpackInstaller 手动整合包任务 → GclDialog 进度/结果弹窗）；模组页加「打开 mods 目录」（GclFilesPage）；新增插件管理页 GclPluginsPage（PluginManager 插件列表开关 + 在线获取入口），设置主页「系统」分组加入口 |
| `08009a7` | 修三处编译错误（`repository.versions` 判断、`R` 导入、`View.post`） |
| `bcf0c52` | 修模拟器实测发现的真问题：整合包导入此前一律按「手动整合包」处理（`getModpackInstallTask(profile, file, name, charset)` 的 isManuallyCreated=true 分支），导致任何 .mrpack 都报「安装失败」；改为先 `ModpackHelper.readModpackManifest` 识别类型（清单类走 `getModpackInstallTask(context, profile, file, manifest, name)`，只有 `ManuallyCreatedModpackException` 才走手动整合包），`UnsupportedModpackException` 弹可读「无法导入」说明，安装失败文案不再直接显示 `/cache/gcl_import_*.mrpack` 内部路径 |
| `1c94a7d` | 键位布局页（GclKeysPage）新增「从文件导入布局」：选 .json → `LayoutConverter.isZl2Layout` 自动识别 → ZL2 经 `LayoutConverter.convertZl2ToFcl` 转换 → `Controllers.addController` 入列并刷新本页 |
| `4b72ab6` | 下载队列支持暂停/继续/重试：`DownloadTaskInfo` 增 `retryAction/failed/paused`，`DownloadManager` 增 6 参 `submit`、`pause/retry/remove`，取消先从列表移除；任务失败保留条目可重试；`GclSitesUI.startFileDownload` 给模组/资源包/光影下载带重试工厂；`GclDownloadsPage` 增暂停/继续/重试/移除按钮。模组页增「检查更新」：复用 `ModCheckUpdatesTask` + `ModUpdatesPage.ModUpdateTask`（构造改 public）列更新清单并一键升级。新增 `GclMultiplayerPage`：联机方式「陶瓦联机 / EasyTier 直连」并列切换（选择存 SharedPreferences gcl_multiplayer.mode），`GclRouter.openMultiplayer` 改走该页 |
| `cf95143` | 修 `AndroidUtilKt` 包名（`com.mio.util.AndroidUtilKt`）编译错误 |
| 版本号 | `FCL/build.gradle.kts`：versionCode 100001 / versionName GV1.0.1；`docs/releases/gv1.0.1.md` 发布说明 |

## EVIDENCE

- 产物：远端 `GCLTeam/GCL-MC` main 至 `1c94a7d`；GitHub Actions（workflow_dispatch，非 tag 不发 Release）对 `08009a7` 运行 `52974258473` success（单测 + arm64-v8a release APK），artifact `gcl-release-arm64-v8a` id 18334481291（79,950,878 B，解压 APK 82,290,286 B）。
- 实测环境：L122222 笔记本闪电模拟器（LDPlayer 内核，`emulator-5554`，x86_64 + arm64-v8a 转译，Android 9，1600×900，离线账户 TestPlayer），用 `D:\shandian\SDPlayer\adb.exe` 装上面这份 08009a7 产物 APK（包名 `com.gcl.launcher`，versionName GV1.0 / 100000）。
- 实测通过（截图存 `E:\GCL-test\gv101\shots\`）：
  - 01 首页：单张轮播卡时无圆点行（单页隐藏生效）；02/27 站点 Tab 新版下载中心：标题副标题、搜索框、导入整合包行、四类 chip、提示文案、下方四张站点卡、右上角「下载任务」；05 搜 `sodium` 7 秒出「共 40 条结果」，Modrinth + CurseForge 合并、中文名「钠 (Sodium)」、下载数与作者显示；06 版本选择列表（按 MC 版本 + 加载器列出，未选实例时不带「兼容」前缀）；07 未选实例点安装提示「还没有实例 / 请先到版本页安装」；08 我的页「下载任务」行；09 下载任务页空态；11/12 设置页（更多工具含悬浮球与主页）；13/14 设置主页系统分组「插件管理」；15 插件管理页（空态 + 在线获取插件入口，正常打开无崩溃）；16/17/18 外观页 Liquid Glass 玻璃强度 + 界面缩放六档弹窗（75%–200%，当前 100% 高亮）；19 选 125% 后应用重建生效（字与控件整体放大、界面可用）；20/21 125% 下我的页正常；22–25 外观页显示 125% 且再开弹窗 125% 高亮（持久化生效）；26 选回 100% 恢复正常；28/29 导入整合包拉起系统文件选择器（DocumentsUI），仅 .mrpack 可选；30 选中测试包后走出导入流程（见缺陷 1）
- 实测发现缺陷并已修：①整合包导入一律报「安装失败」且提示直接显示 /data/user/0/.../cache/gcl_import_*.mrpack —— 根因见 `bcf0c52`；②导入失败弹窗文案是内部路径，非用户可读原因。两条均在 bcf0c52 修复，待新 APK 复验。
- 证据：Actions run 52974258473 success；前两次 run 52973017806 success（1a0c0bb）、52973586587 failure（f0ab1d0，三处编译错误已在 08009a7 修复）；bcf0c52 与 1c94a7d 的 CI 结果见下；`bcf0c52` run `52980746361` success、`1c94a7d` run `52980957610` success（均单测 + arm64 release 编译通过，未发 Release）。

## 实测记录（补充）

- 测试包：`E:\GCL-test\gv101\testpack\EmuTestPack.mrpack`（modrinth.index.json，formatVersion 1，minecraft 1.20.1 + fabric-loader 0.15.11，files 为空），已 push 到模拟器 `/sdcard/Download/`。
- 注意：未创建 Minecraft 实例，模组页内容（搜索 / 长按删除 / 打开 mods 目录）在模拟器上无法进入，未实测；真实下载入队与进度（版本安装体积大）未跑。

## 发布（2026-12-31）

- tag `gv1.0.1` → GitHub Actions run 52984275237 success，已发布 GitHub Release `gv1.0.1`：资产 `GCL-GV1.0.1-arm64-v8a.apk`（82,304,054 B，SHA-256 `2381f48dc92307cd97daa541066c22e1f8e9a84718659cda04579c463087a34d`）、`SHA256SUMS.txt`、`GCL-website-gv1.0.1.zip`。
- 官网 gh-pages 已同步：Android 卡片、默认下载弹窗、三处直链改为 `gv1.0.1/GCL-GV1.0.1-arm64-v8a.apk`（提交 957d798 + fdc5bbb 修正标签路径）；Windows / macOS / GCL Lite 仍指向 1.8.1 并在版本说明里写明尚未发布 GV1.0.x。
- 新的 GV1.0.1 安装包未在 L122222 模拟器复验：该机直连 github.com:443 下载失败（超时/SSL），CI 编译与单测已通过。

## 未完成（如实）

1. bcf0c52（整合包导入修复）与 1c94a7d（键位导入）的 CI 编译已过，但新 APK 尚未装到模拟器复验（旧 08009a7 产物上复现的导入失败待新包确认已修）；未打 tag、未发 GV1.0.1 Release。
2. 下载任务页缺暂停/重试（上游 TaskExecutor 只支持取消，没有暂停原语）。
3. 模组页「检查更新一键升级」未做（需按已装 mod 文件名/哈希查 Modrinth 最新版再批量替换）。
4. EasyTier 与陶瓦并列切换入口未做：现多人页（GclMultiplayerLegacyPage → MultiplayerUI）仍是旧 FCL 布局，只有陶瓦联机开关 + 「关于 EasyTier」外链，EasyTier 只在陶瓦内部当传输层用，没有可切换的独立入口。
5. 模拟器无 MC 实例，模组页（搜索 / 长按删除 / 打开 mods 目录）与真实下载安装流程未走到；首页多卡轮播圆点未验（模拟器只有 1 张卡）。
6. 旧 FCL 下载页（DownloadPage 等）代码未删除（仍被旧 UI 路由/整合包旧流程引用）。
7. 官网版本号与下载链接未改（等新 Release 资产出来再同步，避免死链）。
8. GRAPHITE 文档（未完成清单、状态页）与 graphite-docs.ps1 / graphite-lint.ps1 未更新。
