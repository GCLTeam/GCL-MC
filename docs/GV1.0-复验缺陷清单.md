# GV1.0 云手机复验缺陷清单（2026-12-27）

截图目录：`F:\GCL\_docs\v1.8\evidence\云手机GV1.0复验-2026-12-27\`（11 张）
设备：网易云手机·PRO（小米 MI 5X / Android 12 / 1280×960 横屏），APK：GitHub Release `gv1.0` 的 `GCL-GV1.0-arm64-v8a.apk`（已装，版本显示 GV1.0 (100000)）。

## 一、固定 10 步实走结果

| 步 | 内容 | 结果 |
|---|---|---|
| 1 | 安装 GV1.0、记版本号 | 通过：关于页显示 GV1.0 (100000)（step01） |
| 2 | 冷启动→开屏自检→跳过→主界面 | 未走完：开屏自检未截到（装完后应用直接停在旧 设置>关于 页） |
| 3 | 底部 4 页签逐个切换 | 通过（step03-tab-game/version/site/me） |
| 4 | 版本页下载一个原版到完成 | 走通但掉进旧 FCL 安装页；装完返回列表仍显示「获取」（step04、step04b） |
| 5 | 我的→管理版本→选实例 | 通过：进了新详情页 26.4（step05） |
| 6 | 启动面板三档拖动与吸附、点启动 | 面板只有一档（不能拖），五步打勾后点「进入游戏」→ 退回详情页，未进游戏 |
| 7 | 进游戏到主菜单/世界列表/进世界 | 未通过（同 6；D-19 未验到） |
| 8 | 下载与日志/模组/外观/版本设置/键位/设置/关于逐页打开 | 只开到「日志与崩溃报告」（step08），其余未走 |
| 9 | 每页返回逐级退回，无崩溃无卡死 | 未走完 |
| 10 | 杀进程重开数据仍在 | 未走 |

结论：10 步只走完 3 步（1、3、5），L3 门禁未过。已发布的 `gv1.0` 不满足发版门禁（L3 10 步全过）。

## 二、本批截图里能直接看到的 UI 缺陷

| 编号 | 截图 | 现象 | 级别 |
|---|---|---|---|
| U-01 | step03-tab-version、step04b | 版本页四段分段控件选中项是一块纯白圆角块、**没有字**（滑块 elevation 盖住了文字层） | P1 |
| U-02 | step08-logs-page | 「日志与崩溃报告」页路径文字 `/storage/emulated/0/FCL/.../26.4 共 3 项` 与居中标题、返回键叠字；路径被截断 | P1 |
| U-03 | step08-logs-page | 日志行点不动：fcl.log 点按无反应，看不了内容 | P1 |
| U-04 | step04-install-page-legacy | 版本页「获取 → 安装此版本」跳进**旧 FCL 浅紫蓝 Material 安装页**（详情/整合包/模组/资源包/世界），与深色新界面完全两套皮；顶部分页条还被裁掉上半截 | P1（缝合怪） |
| U-05 | step01-about | 「关于 GCL」进的是**旧 FCL 设置壳**（全局游戏设置/启动器设置/插件管理/关于 四个横排 tab），与新设置页两套并存；旧壳大标题「设置」被顶栏裁切并与「我的」叠字 | P1（缝合怪） |
| U-06 | step01-about | 该旧设置页内容底部被底部标签栏盖住（更新内容卡片下半截压在 tab 栏下） | P1 |
| U-07 | step04-install-success | 安装成功弹窗、下载进度弹窗仍是白底 Material 对话框，与深色主题割裂 | P2 |
| U-08 | step04b | 安装 26.4 成功后返回版本页，26.4 仍显示「获取」而不是「已安装」（列表状态没刷新） | P1 |
| U-09 | step03-tab-game | 首页顶部轮播卡片错位：左边一张只露「.1」，右边「Minecraft 26.4…」被屏幕边裁断 | P2 |
| U-10 | step03-tab-me | 「管理版本」入口进的是单个版本的详情页（当前选中版本），名不副实；「外观」右侧值仍显示「透明」 | P2 |
| U-11 | step06-launch-ready | 启动面板五步清单把「启动游戏进程」也打勾了，但此时游戏还没启动；点「进入游戏」后没有反应、退回详情页（未进游戏） | P0 |
| U-12 | step05-manage-versions | 详情页未显示「删除/重命名」等版本管理动作（管理版本入口的承诺功能缺位） | P2 |
| U-13 | step03-tab-me | 我的页底部「关于 GCL」卡片下沿与底部标签栏胶囊重叠，页脚文字夹在缝里 | P2 |
| U-14 | step04 安装过程 | 安装/下载全过程仍是旧 FCL 页面；新版本页的「获取」只是把旧页换皮壳拉出来 | P1 |

## 三、下一批（GV1.0.1）修复顺序

1. U-11 P0：点「进入游戏」无反应（查 launchVersionById → launchSelectedVersion → launchVersion → QuarkPromo/Vulkan/Java 弹窗链路，fcl.log 10:15 有记录）。
2. U-01 / U-02 / U-03 / U-08：本批已在代码里改（见 commit）。
3. U-04 / U-05 / U-06：旧 FCL 页清零（B2 批）：安装页、设置壳、关于页改走新 gclui 页面。
4. U-09 / U-10 / U-12 / U-13：样式/入口/文案对齐。
5. 修完重出包（GV1.0.1），云手机重走固定 10 步，全过再谈发版。
## 第二批修复（commit 2b6cdcc，GV1.0.1 重建包，2026-12-27）

| 项 | 内容 | 状态 |
|---|---|---|
| 主页配图 | `GclData.artPool` 剔除带「Tricky Trials / 1.21 UPDATE」字样的 hero3/hero4，拆出只给 1.21.x 的 `art121`；新增 `artFor(id, ordinal)` 按版本号哈希稳定选图、`uniqueArtFor(id, used)` 同屏去重；`itemOf` 用它；`GclHomeUI` 最新版轮播不再写死 hero3，缩略图按序错开 | 已改，待新包复验 |
| 账户头像 | 首页右上角、「我的」账户卡原本用应用图标 `gcl_icon`，改为 `GclKit.accountAvatar`：账户名首字 + 按名字固定底色圆角方块 | 已改，待新包复验 |
| P0 进入游戏无反应 | `MainActivity.launchVersionById` 加 `java.util.logging` 埋点（id / repoLoaded / hasVersion / selectedBefore / controllers）；`profile.selectedVersion != versionId` 时先刷新版本列表再重设，仍不行弹 `FCLAlertDialog`；`launchVersion` 也加日志 | 已加日志与可见失败提示；根因待新包读 `fcl.log` |
| 旧 FCL 页清零（U-04/05/06） | 安装页 `VersionInstallInfoPage`+downloadUI、「关于 GCL」走旧 SettingUI 壳、旧下载/管理页 | 未开工 |
| 样式项 U-07/09/10/12/13 | 白底 Material 弹窗、轮播错位、管理版本名不副实、详情页无删除/重命名、我的页底部留白 | 未开工 |
| U-08 安装后版本页仍显示「获取」 | 需 `repository.refreshVersionsAsync()` 刷新后重读 | 未修 |

发布包资产已替换为新构建（`GCL-GV1.0-arm64-v8a.apk`，SHA256 `455f41764a5701587e0ea1ec35b1f7ae4a9f0339ba877e44e4798d0da1b26b43`），`SHA256SUMS.txt` 已同步。

## 第三批修复（commit 合并于 main，CI run 52050633492 success，2026-12-27）

| 项 | 内容 |
|---|---|
| U-04/U-14 旧安装页 | 新增 `GclInstallPage`（原生深色）：版本名输入、安装器（Fabric/Forge/NeoForge/OptiFine/Quilt…）版本选择（走 DownloadProviders 清单 + 深色列表弹窗）、安装进度弹窗、成功/失败弹窗；复用 GameBuilder 真实任务链。`MainActivity.installVersionById`、`GclVanillaUI.openInstall` 改走 `GclRouter.openInstall` |
| U-05/U-06 旧设置壳/关于页 | 新增 `GclAboutPage`（承载已重做的 AboutPage 内容，不再套 SettingUI 四 tab 壳）；新增 `GclMoreSettingsPage`（下载源、自动/最大并发连接、检查更新）；`MainActivity.openAbout`、`GclSettingsHomePage/GclSettingsPage` 的「更多系统设置」及下载源/并发/内存/JVM 项均在页内完成，不再 `openSettings()` 切旧壳 |
| U-07 白底弹窗 | 新增 `GclDialog`（深色圆角卡片，跟随 GclTheme 明暗）：alert / alertScroll / confirm / list / input / progress；替换 gclui 内全部 `android.app.AlertDialog` 选择与提示弹窗（设置主页、设置页、文件夹、最新版迁移、日志查看、检查更新） |
| U-08 安装后不刷新 | 安装成功回调里 `UIManager.instance.versionUI.refreshProfile()`；`GclVersionsUI.reload` 线程内先 `repository.refreshVersions()` |
| U-09 轮播错位 | 首页轮播按 `track.width` 实测宽度重排每张卡并归零滚动，滚动下标用实测宽度取整 |
| U-10 管理版本/外观值 | 「管理版本」改为打开「版本」页签（已安装列表）；「外观」右侧值改为当前主题模式（深色/浅色/跟随系统） |
| U-12 详情页无管理动作 | 详情页新增「重命名版本」(`repository.renameVersion`) 与「删除实例」(`repository.removeVersionFromDisk`)，不再跳旧管理页；新增 `ic_gcl_trash` 矢量图标 |
| U-13 我的页底部遮挡 | 页脚留白 110dp → 132dp |
| 下载/下载管理入口 | 版本页「+」、我的页「下载管理」→ 全版本列表（再进新版安装页），不再进旧 DownloadUI |
| 仍未清零 | 账户登录（GclAccountPage → 旧 AccountUI）、键位（GclKeysPage → 旧 ControllerUI）两处仍进旧 FCL 页；旧 SettingUI / DownloadUI / ManageUI / AccountUI / ControllerUI 代码未删（已无新界面入口，除上述两处） |

发布资产 `GCL-GV1.0-arm64-v8a.apk` 已替换为本次构建，SHA256 `2174d7f7b88f623ef415949a04b020540bcacdfe2b3881e298c59451e00655e7`；`SHA256SUMS.txt` 已同步。

## 第四批修复（commit fb26d99 + 修 GclGlass 字面量，CI 52062162629 success，2026-12-27）

| 项 | 内容 | 真机复验（云手机小米 5X，Android 12） |
|---|---|---|
| P0 点进入游戏无反应 / 启动后必崩 | 云手机 latest.log 坐实根因：`Device [AMD Radeon Graphics (RADV POLARIS10)] does not support Vulkan 1.2` → `Failed to create backend Vulkan` → `BackendCreationException (VulkanBackend.checkDeviceSuitability:401)`。`GclDialog.choice()` 新增多按钮深色弹窗；`MainActivity` Vulkan 链全部换 GclDialog（UNSUPPORTED / NEED_CHECK 不支持时弹「设备不支持 Vulkan 渲染」→ 一键设 `graphicsBackend=opengl` + `renderer=Renderer.ID_MOBILEGLUES` 再启动）；登录异常、启动错误、`GameMenu.onExit` 同样换 GclDialog；新增 `VulkanCrashDetector`：崩溃页读到 Vulkan 失败自动切 OpenGL+MobileGlues 并在副标题明示「本机 GPU 不支持 Vulkan 1.2，已自动改用 OpenGL + MobileGlues 渲染器。点「重启游戏」即可用新渲染器重试」；`SplashActivity` 安全模式弹窗换 GclDialog；删除 `SkipLoginDialog`/`TipReLoginLoginDialog` | **通过**：崩溃页出现上述明示文案；设置页「渲染器」显示 `MobileGlues (OpenGL 4.0)`；随后「继续游戏→进入游戏」直达 Minecraft 26.4.1 主菜单（单人游戏/多人游戏/Minecraft Realms/选项…），连续两次复现可进 |
| 启动面板假五步打勾（U-11 再现） | `GclLaunchSheet` 重写：去掉假清单，改为如实说明「点进入游戏后真实检查、GPU 不支持 Vulkan 时自动改用 OpenGL + MobileGlues」 | **通过**：面板只显示版本头 + 一段说明 + 「进入游戏」按钮，无打勾清单 |
| 推入页顶栏叠字 / 裁切 | `GclPushPage.pushHeader` 改不透明黑底、返回字样固定「返回」；`GclAboutPage` 加同一 pushHeader、内容下移 statusBar+54dp | **部分通过→第五批补修**：叠字已消失，但设置/账户/键位等页首条内容仍被固定顶栏盖住（见第五批） |
| 缩略图重复 | `GclData.artPool` 扩为 6 张（新增 hero5 雪原村庄、hero6 珊瑚海洋）；`GclHomeUI` 缩略图前两张与轮播一致，其余去重 | **通过**：主页「继续游玩」一排 5 张各不相同（蓝洞/樱花/封面/珊瑚海底/雪原村庄）；新增 `GclArtSelectionTest` 回归测试 |
| 首页卡片图片/图标不对 | `GclData.artFor/uniqueArtFor` 按版本哈希稳定选图 + 同屏去重；整合包用文件夹图标 | 已改；主页轮播与缩略图与版本对应正确 |
| 旧页清零：账户 / 键位 | `GclAccountPage` 重写为页内账户列表点选切换 + 离线账户 `GclDialog.input` 直接创建；`GclKeysPage` 重写为页内控制器布局列表（写 `VersionSetting.controller`，注明自定义拖拽编辑未内置） | **通过**：两页均为新深色页，不再跳旧 AccountUI / ControllerUI |
| 真折射液态玻璃 + 动效 | `GclGlass` 重写（根视图 0.5 倍快照 + 箱式模糊 + 圆角 SDF 边缘折射位移 + RGB 色散 + 顶部柔光/折射描边/底部内阴影，刷新合并 90ms）；`GclRouter` 推入/退出尊重 `GclMotion.reduceMotion`（系统关动画时不滑入） | **通过**：启动面板/底部导航可见真实背景模糊与玻璃描边；无卡顿 |

## 第五批修复（commit c203fec，CI 52067721334 success，2026-12-27）

| 项 | 内容 | 复验 |
|---|---|---|
| 推入页首条内容被固定顶栏盖住（第四批遗留） | 根因：`GclPushPage.frameWithHeader` 把「状态栏+54dp」占位 `col.addView` 追加到了 col **末尾**，先建内容再调用的页面（设置/更多系统设置/账户/键位/外观/安装页等）内容从 y=0 起画，被固定顶栏盖住——表现为「返回」后面叠着半截页面标题、首条卡片被裁。改为 `col.addView(spacer, 0, …)` 插到 index 0；先调 `frameWithHeader` 再追加内容的 `GclFilesPage` 结果不变 | **通过**（云手机装第五批包后）：设置页首项「下载源」卡片完整显示在顶栏下方；账户页「tester 离线账户」卡片完整；键位布局页预览图与列表完整；关于 GCL 页图标/版本/统计卡完整，无叠字裁切 |

> 观察（非应用缺陷）：网易云手机在游玩时会在屏幕顶部叠一条绿色「您正在享受免费畅玩权益…【菜单】开通会员…」提示条，覆盖应用顶栏区域；截图里顶栏「返回/标题」被绿色遮挡属云手机提示条，不是 GCL 界面问题。

发布包资产 `GCL-GV1.0-arm64-v8a.apk` 已替换为第五批构建（82,254,258 B，SHA256 `1f571f0dbf36268f3d4731c0cccaf2254620aa31c8178e731bd3620efcf13a7b`），`SHA256SUMS.txt` 已同步。

> 下载注意：`ghfile.geekertao.top` 等走 JsDelivr 的镜像会按 URL 缓存旧 APK，替换 Release 资产后需在链接后加 `?v=…` 破缓存或直接走 GitHub。

## 第六批修复（commit c764da1，CI 52932094360 success，2026-12-31，按 S 问卷四项拍板）

| 项 | 内容 | 复验 |
|---|---|---|
| 崩溃页「重启游戏」一键重进 | `JVMCrashActivity`：游戏进程崩溃（`isGame=true`）时把当前选中版本 id 经 `EXTRA_AUTO_LAUNCH_VERSION`（`gcl_auto_launch_version`）交给 `SplashActivity` 透传 `MainActivity`；主界面初始化（走开屏自检则自检收尾、未走则 800ms 后）调用 `consumeAutoLaunch()` 直接 `launchVersionById`，不再回主页让人再点继续游戏；启动失败 Toast 报错 | 未复验（云手机被拦，见下） |
| 键位页拖拽/缩放/保存 | 新增 `GclKeyEditorView` + `GclKeyGeometry`：按 Controller 的 ViewGroup 按键数据以屏幕比例画在画布上，拖动改位置、拖右下角圆点改大小，松手 `controller.saveToDisk()` 写回 `percentageWidth/Height`（reference SCREEN_WIDTH/HEIGHT）；`GclKeysPage` 接入该编辑器并保留下方控制器布局切换列表。新增纯 JVM 回归测试 `GclKeyGeometryTest`，随 CI `Unit tests` 步通过 | 未复验（同上） |
| 微软 / 外置登录深色 | 新增 `GclLoginDialog`：微软正版（`Accounts.FACTORY_MICROSOFT`）与外置登录（`Accounts.FACTORY_AUTHLIB_INJECTOR`）的账号密码/验证码/进度/错误/多角色选择整套换深色 Dialog（多角色用 `GclCharacterSelector` 深色版）；`GclAccountPage` 接入，不再弹旧 FCL 白底框 | 未复验（同上） |
| 版本号 | 按 S 选择题拍板：**保持 GV1.0（versionCode 100000）不升**；`tag gv1.0` 未动，只替换 Release 资产 | 已按拍板执行 |

发布包资产 `GCL-GV1.0-arm64-v8a.apk` 已替换为第六批构建（82,269,926 B，SHA256 `3860e6396f9d8a7f24d1ab3ba517f73752b8459a4b47f3ac83764ce39b8df53a`）；`SHA256SUMS.txt`（90 B，sha256 `f86b73441879f94e1702ddf48ab4124b3c8e7df9f8e7a40998a98021408b1985`）已同步；旧资产（旧 APK 与旧 SHA256SUMS.txt）已删。

### 第六批真机复验：未执行（云手机被拦，2026-12-31）

- 旧入口 `https://cg.163.com/run.html?code=mobile&id=1798265896197&inline=1` 打开弹「由于您太久没回来游戏已关闭…请尝试自行重开游戏」，点「确定」回首页，再进同一 URL 仍同样弹窗——旧会话已失效。
- 从首页「云手机 → 秒玩」重开，两处入口都弹「您的云手机体验资格已到期」（按钮只有「取消」「成为会员」）；按提示点了页面右上角每日签到（今日为连续第 1 天），签到奖励是头像框 2 天 / 开房特权卡 1 张 / 云电脑 4070Ti 15 分钟 / 高配云真机 10 分钟 / 端游 5 分钟，**不含云手机体验资格**；签完再点云手机仍是同一弹窗。签到规则写明体验资格「延长至奖励天数，不可叠加」「体验期超过奖励天数时，不可领取」。
- 未点任何付费/充值入口，未做实名、未注册新账号。**新包未装机、固定 10 步未执行，本轮没有任何真机通过结论**；真机结论仍停在上一轮「只过 1/3/5，L3 未过」。
- 留证：`F:\GCL\_docs\v1.8\evidence\云手机GV1.0复验-2026-12-27\云手机GV1.0复验-20261231\`（3 张 PNG 共 968,083 B + `走查记录.md`）。

> 待 S 拍板：账号「用户aaaenAMo8」的云手机体验资格已到期——是等连续签到到发资格那天再复验，还是由 S 决定是否为该账号开通会员后复验；在此之前第六批只能算「已改、已出包、未上真机」。
