# GCL GV1.0.3 重做计划（安卓 UI/交互 + 官网前端 + 内置为爱发电）

> 锁定时间：2027-01-02 17:10（DESKTOP-5J65LC8 本机 `Get-Date`）
> 地位：**本轮唯一执行正本**。任何 AI 从 `AGENTS.md`、`HANDOFF.md`、`STYLE-LOCK.md`、`STATUS.md` 或未完成清单进来，最终都只执行这一份；这几处不再另写第二套步骤。
> 口径来源：S 于 2027-01-02 在本对话中完成的 3 轮选择题与现场补充原话。S 的最新现场指令高于本文，但执行 AI 不得自行猜测或替 S 扩权。

---

## 0. 60 秒速读（AI 先读完这 20 条再动手）

1. **本轮做什么**：把 GCL 安卓 App **所有用户能点到的界面**推倒重写为原生 Kotlin View 界面，同步重做官网 `website/` 前端，并在 App 内置「为爱发电」页面；验收通过后发布正式版 `GV1.0.3`。
2. **不重写什么**：已验证的游戏启动与下载业务底层保留（LWJGL 3.3.3 启动前自动检查补齐、可用下载镜像与哈希校验、按设备 ABI 匹配更新 APK 并校验文件头、`GclUpdateRules` 版本比较映射、共享实时模糊卡顿优化成果）。「全部推倒重写」指 **UI 表现层与交互层**，不是重写启动、下载、登录鉴权引擎。
3. **桌面端不动**：桌面端 `v1.8.3` 已正式上线，本轮不改桌面代码，**绝不移动、删除或重发 tag `v1.8.3`**。
4. **版本号不动**：保持 `versionName="GV1.0.3"`、`versionCode=100030`，正式 tag 名为 `gv1.0.3`（不得另起 `GV1.0.31` 等新版本名）。
5. **旧 UI 全部清掉**：4 套并存的设置类合并为 1 套；`GclAboutPage` 不再包旧 `AboutPage`；`GclLegacyPages` 不再挂旧 `MultiplayerUI`/`GclFoldersUI`/`GclExtrasUI`/`GclVanillaUI`；`com.tungsten.fcl.ui` 下的旧界面类在全部切流且确认零引用后删除（纯工具/常量类先抽离到非 UI 包再删，别误删业务工具）。
6. **视觉基调**：Apple 原生人机界面（HIG）式秩序，高级黑白灰 + 深浅双主题完整令牌；禁彩色/紫色 AI 渐变、霓虹光晕、装饰点阵、空洞英文眉题、emoji 堆砌、感叹号、满屏玻璃叠层。
7. **颜色铁律**：界面内薄荷绿 **只出现在开关（`GclSwitch`）开启态**；删除等破坏性按钮用系统红；桌面应用图标 **保持现有黑白绿不动**（那是 S 之前亲自定的，别去改图标）。
8. **底栏定稿**：去掉右侧独立悬浮 `tab_search` 搜索圆钮；改为 **贴底原生标签栏**（5 个标签等宽、细分割线、非玻璃胶囊），5 个标签名称与顺序沿用 `MainActivity.setLabels`（含第 4 个「联机」）；搜索功能放进「下载」页顶部。
9. **首页定稿**：工具型简洁首页（浅灰/深黑干净底色 + 当前账号与选中版本 + 明确「开始游戏」主按钮 + 已装版本/最近游玩分组列表），不再做「满屏樱花壁纸海报 + 白胶囊」。
10. **「联机」直达**：点击底栏「联机」直接切到原生联机页（同一页内完成联机方式与参数操作），删掉「先弹说明页、再点一行打开陶瓦旧 UI」的跳转链；旧「怎么用 1…2…3…」大段说明书文案删除。
11. **外观页真固定**：两行标准分段控件，操作按钮真正固定在屏幕底部（不放进 `ScrollView` 滚动），代码与文案口径一致；返回栏尊重传入来源文字（修掉 `GclPushPage` 把所有返回强制写成「返回」的 bug，例如允许显示「‹ 我的」）。
12. **关于页去假**：宣传副标题与官网宣传位不再写「基于 FCL 1.3.5.3 重构」；在「关于 → 开源许可」子页和官网页脚按开源协议保留 FCL/LWJGL 等真实署名。删掉无联网判断的静态「已是最新发行版」胶囊，改为真实版本号 `GV1.0.3 (100030)` + 手动「检查更新」（点击才联网查 GitHub，如实显示最新/有新版/检查失败）。
13. **内置「为爱发电」（最终口径）**：只做 **跳转爱发电主页 + Star 与代码贡献入口**。**不内置微信/支付宝收款码图，不做在线收款码下发，不做赞助名单**（S 担心收款码过期后旧 APK 改不了，已拍板只跳爱发电；此项覆盖第一轮多选里曾勾过双码的旧记录）。入口放「我的」页独立一行（关于页可放同一目标入口），绝不弹启动赞助窗、绝不解锁功能、绝不加支付或统计 SDK。
14. **爱发电链接由执行 AI 到时候再问 S**：当前链接为「未开通」。`strings.xml` 里预留 `gcl_afdian_url` 配置位（默认空串）。执行到 M2 收尾打包前，执行 AI **必须主动问 S 要爱发电链接**；若 S 答未开通，AI 打开爱发电官方页面协助开通，**注册、实名、收款账户绑定全部由 S 本人在浏览器填写**，AI 不索取或经手密码、验证码、身份证、银行卡。拿到真实链接后核验为官方域名且 HTTP 200、创作者归属与 S 确认一致再填入；严禁放假链接或占位链接发版。
15. **S 三次亲自把关，禁止代理自审直接发版**：
    - **Gate A（原型）**：可交互 HTML/CSS 原型截图给 S 看，S 点头前不写正式 Kotlin UI。
    - **Gate B（模拟器实拍）**：Kotlin 包在模拟器走查实拍给 S 看，S 点头前不启动 5 小时长测。
    - **Gate C（发版终审）**：长测与门禁全过后，把包、数据、截图交 S，**只有 S 明确回「发」或同义批准，才打 tag、发 Release、上线 `gh-pages`**。
    - 三个 Gate 天然就是 dev-kit 的换窗点：每到 Gate 写好 `HANDOFF.md` 停下交 S；S 审完另开新窗口只读 `AGENTS.md` + 本正本 + `HANDOFF.md` 继续。
16. **长测防凑时长**：满 `totalSpanMinutes >= 300`（目标 312 分钟）之外，必须校验 `soak.csv` **单轮最大间隔 <= max(10 分钟, 5×中位轮间隔)**（旧基线第 225 轮曾跨 14h41m 靠休眠凑出 1093 分钟，不算数），0 fatal / 0 ANR / 0 nativeCrash，落点命中率 >=0.95，且人工看 15s/30s 截图确认进了 1.21.7 游戏画面。
17. **预览与实现必须同源**：原型页面结构由一份结构化清单（`prototype/ui-spec.json`）驱动，Kotlin 页面按同一份分组与行清单实现并写单测核对，从根上杜绝「预览图只画 5 行、代码实际 8 行、底栏结构画错」的假预览。
18. **代码干净像老手写的**：复用并收敛 `GclTheme`、`GclKit`、`GclUi`、`GclSegmentedView`；不引第三方 UI 库、不引 Compose、不引支付捐赠库；重做代码中文文案 100% 进 `strings.xml`；无 TODO、无注释掉的旧代码、无死代码、无未用 import、无刷屏 Log、无 `if (x || true)`、无过期注释。每修一个 bug 补最小回归断言。
19. **git 与机器纪律**：禁 `git add -A` 和 `git add .`；`website/patches/`、`buildings/` 绝不动；DESKTOP 直连 GitHub 超时，推 GitHub 走 vm 已登录的 `gh` 或 git bundle 经 CDN 中转；F 盘正本在 DESKTOP-5J65LC8；文档时间一律取执行机本机 `Get-Date` 且不写未来时间。
20. **诚实声明**：模拟器是 Android 9 x86_64（带 ARM 翻译），arm64 正式包来自同代码 CI 构建，物理 arm64 手机未实测——发布说明、官网和汇报都必须写明，不得写「真机全过」。

---

## 1. 范围边界与承重墙

### 1.1 本轮做
- 安卓 App 全部用户可触达页面的 UI 与交互重写、旧 UI 类与旧布局清理、设置入口合并、深浅双主题令牌统一、应用内置「为爱发电」页、关于页真实检查更新与开源许可子页。
- 官网 `website/` 视觉、版式与前端交互重做，真实下载直链、真实包大小与 SHA256、新版 UI 实拍图替换。
- 仓库工程整洁与开源协作基础：补/收敛 `CONTRIBUTING.md`（给人看怎么参与贡献，配合「为爱发电」页入口），清理重做范围内的旧 UI 死代码。

### 1.2 本轮不做
- 不重写游戏启动底层、LWJGL 自动补齐、下载镜像与哈希校验、ABI 匹配更新、`GclUpdateRules` 比较逻辑（除非实测复现新 bug，先复现再最小修并补测试）。
- 不改桌面端 `desktop/` 代码，不动 `v1.8.3` tag 与 Release。
- 不新增支付 SDK、统计 SDK、广告 SDK、云后端；不做赞助名单功能；不改应用图标；不改底栏 5 个标签名称与顺序。
- 不发 QQ 公告（只写本地原文 md 存档）、不回 B 站评论、不动已发 B 站视频与置顶。

### 1.3 承重墙（允许动的边界写清楚）
| 项 | 规则 | 允许的小调整 |
| --- | --- | --- |
| `MainActivity` 0–14 页注册表与 `uiManager` 页索引 | 不动索引映射关系，推入页继续走 `GclRouter.push` 不占 tab 索引 | 可删 `MainActivity` 中 `tabSearch` 控件绑定；可把 `openTab(3)` 从「推联机浮层」改为切换到第 4 个 tab（联机 tab 本身在 0–14 注册表内正常映射，不再借用 `openMultiplayer` 推全屏浮层） |
| `activity_main.xml` 底栏布局 | 底栏标签文案来自 `MainActivity.setLabels` | 允许把 `tab_bar` 改为贴底通栏（去 `marginEnd=84dp`、去圆角胶囊玻璃、加底 inset），删除 `tab_search` 独立圆钮；搜索入口放「下载」页顶部 |
| `GclGlass` | 若保留该类，`EXACTLY` 测量规则不改；现有滚动/模糊卡顿优化不回退 | 新主界面默认不使用玻璃模糊胶囊，底栏用普通背景色 + 顶部分割线；非必要不给新卡片叠玻璃 |
| 版本与更新 | `GV1.0.3` / `100030` 不变；`GclUpdateRules` 大于 `100024` 的映射不变 | 关于页与官网「检查更新」复用该规则，不另写第二套版本比较 |
| 应用图标 | 黑白绿 G 图标不动（`mipmap`/`drawable` 启动器图标不改） | 关于页内展示的应用图标也不得私自加绿块或重绘 |
| 键位几何等已验证工具逻辑 | 键位页拖拽/缩放/保存的几何计算与 `GclKeyGeometryTest` 保护逻辑保留 | 键位页的外观容器与触控视觉可重写为原生卡片样式，但几何行为须过原测试 |

---

## 2. 视觉与代码「去 AI 味」硬规格

### S 补充风格定调：Linear 风格 + iOS 风格（2027-01-02 现场指令）
- 启动器概念与官网原型统一采用 **Linear 风格 + iOS 风格**：Linear 的细分割线、干净留白、medium/semibold 字重层级与克制灰阶层级，结合 iOS 的分组圆角卡片、原生导航栏与贴底 5 标签栏。
- 色板不另起：严格沿用 §2.1 黑白灰令牌（浅 `#F2F2F7`/`#FFFFFF`、深 `#0B0B0C`/`#1C1C1E`、次文字 `#6C6C70`/`#8E8E93`、主按钮黑白反转、删除 `#FF3B30`/`#FF453A`），薄荷绿仍只出现在开关开启态；禁紫蓝强调色、禁海报壁纸、禁渐变玻璃、禁 emoji、禁感叹号。

参考对象：iOS「设置」「TestFlight」等原生工具 App 的信息层级（分组圆角列表、明确导航栏、克制的字重与颜色），只借交互与版式原则；图标全部用项目自绘原创矢量 drawable，**不盗用 SF Symbols、Mojang、网易或其他 App 的素材**。动工前可去 GitHub 看成熟开源 Android 工具 App 的分组列表与适配器写法（遵循 Apache-2.0/MIT 等兼容许可证的成熟工具项目），只参考结构，不整库搬运、不引入重型第三方 UI 依赖。

### 2.1 颜色令牌（集中写进 `GclTheme.kt`，页面里禁止散落字面量）
| 令牌用途 | 浅色 | 深色 |
| --- | --- | --- |
| 页面底 `bgPage` | `#F2F2F7` | `#0B0B0C` |
| 分组卡片底 `bgCard` | `#FFFFFF`（仅此处令牌值） | `#1C1C1E` |
| 次级底/按压态 `bgFill` | `#E5E5EA` | `#2C2C2E` |
| 主文字 `textPrimary` | `#1C1C1E` | `#F2F2F7` |
| 次文字 `textSecondary` | `#6C6C70` | `#8E8E93` |
| 分割线 `hairline` | `#D1D1D6`（0.5–1dp） | `#2C2C2E` |
| 主按钮底/字 | 底 `#1C1C1E`、字 `#FFFFFF` | 底 `#F2F2F7`、字 `#1C1C1E` |
| 开关开启态 `switchOn` | 薄荷绿沿用现有开关色值（全界面只此一处语义） | 同左 |
| 破坏性操作 `destructive` | `#FF3B30` | `#FF453A` |

- 背景图遮罩或图片上的白色文字若确需白/黑，集中定义为带名字的令牌（如 `onImageText`），禁止在各页 `setBackgroundColor(Color.BLACK)`。`GclDetailPage`、`GclPaintActivity`、`GclLookPage` 等处写死的 `Color.BLACK` / `0xFF141416` / 白字必须改为跟随 `GclTheme`。
- 收敛 `GclTheme` 里的彩色色票：删掉重做后无引用的 `orange/purple/teal/pink/yellow` 常量与通用 `green()` 包装，开关色改名为语义明确的 `switchOn`（避免按钮再去调 `green()`）。

### 2.2 尺寸、圆角、字阶与间距
- **圆角只准 3 档令牌**：`radiusCard=12dp`（分组卡片、主按钮、输入框、预览卡统一用 12）、`radiusSmall=8dp`（缩略图、小标签）、`radiusSheet=16dp`（底部弹窗/对话框）。消灭 14/18/20/22/24/28/31dp 混用。
- **底栏**：贴底通栏，高 `56dp` + 底部导航栏安全区 inset；顶部 1dp（0.5dp 物理像素）分割线；背景用 `bgPage`（不透明），不叠毛玻璃；5 项等宽，每项线性图标 22dp + 文字 11sp；选中态主文字色 + 字重 Medium，未选中 `textSecondary`。选中态不做大彩色胶囊块。
- **导航栏**：
  - 主 tab 页顶部：大标题 `28sp` SemiBold 左对齐（左 padding 16dp）。
  - 推入页顶栏：高 `52dp` + 顶部状态栏 inset；左侧返回箭头（22dp 原创线性 chevron）+ 返回来源文字 `16sp`（取传入的 `backText`，为空才显示「返回」）；中间或左侧标题 `17sp` Medium。删掉 `GclPushPage.kt` 里 `if (...) "返回"` 强制覆盖 `backText` 的逻辑。
- **列表与分组**：分组标题 `13sp`、`textSecondary`、左缩进 32dp（16 外边距 + 16 内边距），上下间距 8dp/6dp；分组卡片 `radiusCard=12dp`，内部每行最小高 `52dp`、左内边距 `16dp`、右内边距 `16dp`；行间分隔线左缩进 16dp、0.5–1dp 高；右侧 chevron 用 `textSecondary` 线性矢量图（不自绘怪异小三角符号）。
- **字阶**：列表主标题 `16sp`、副标题 `13sp`、正文 `15sp`、按钮文字 `16sp` Medium、页脚说明 `12sp`（`textSecondary`，不用大段灰字教学说明，超过两行的说明改为简短提示或收进「了解更多」）。禁止使用整段「怎么用：1…2…3…」教学墙——功能入口本身应当看得懂，必要时用一句提示。
- **间距**：只用 4 / 8 / 12 / 16 / 24 / 32dp；卡片左右外边距 16dp；内容列表底部 padding 至少为「底栏高 + 底部 inset + 24dp」（重做 `GclUi.fitSystemBars` 底部预留逻辑，确保最后一行滚到底后完整露在底栏上方，绝无「关于 GCL 被底栏压住」）。

### 2.3 动效与反馈
- 列表行按压：背景在 `bgCard` 与 `bgFill` 间 120ms 过渡（或透明度降至 0.6），松手恢复；不做缩放弹跳贴纸感。
- 推入/返回：右进左出 240ms，插值器 `PathInterpolator(0.2f, 0f, 0f, 1f)`，滑动位移不夸张。
- 触感反馈：仅开关与分段选择使用轻量 `HapticFeedbackConstants.CLOCK_TICK`（或系统默认），普通点按不震。
- 禁止页面切换整屏闪烁重绘；切换 tab 只更新变化行或复用已有页面实例（修掉账户切换返回「我的」页不刷新头像/昵称的问题：监听账户数据变化回调或 `onResume` 定向刷新绑定控件）。

### 2.4 文案规则
- **UI 文案减法（S 2027-01-02 指定，`ui-spec.json` 与 M2 Kotlin 同样遵守）**：
  1. 主标题自明时默认不添加辅助说明文字（副标题/小字解释），只写主标题。
  2. 只有必要时才添加辅助小字（危险后果、真实状态值、法律/开源/平台边界、错误原因等）。
  3. 完成界面后必须执行一次「UI 文案减法审查」，逐条检查并删掉可省的辅助小字。
- 短、平实、说人话，不用「极致、匠心、重新定义、赋能、打造、重塑」等宣传套话；不用感叹号；不用 emoji（心形、闪电、点赞图标等一律画线性矢量图）。
- 不写流水账解释注释；只给非显然的计算或兼容逻辑写一句简短注释，改代码时同步改掉旧注释（例如注释还写「薄荷绿」但代码已改白色的地方）。
- 重做与新增 Kotlin 代码中的用户可见中文字符串 **100% 放进 `values-zh/strings.xml`（及默认 `values/strings.xml`）**，用资源引用；写一个小检查脚本扫描本次改动 `.kt` 文件里的中文字面量（`[一-龥]`），结果必须为 0（`Log` tag 也用英文短串）。

---

## 3. 全部页面推倒重写清单（不留旧壳）

> 说明：以下是按源码现状列出的完整重做面。动手前先在仓库里跑一遍页面/弹窗引用扫描（`MainActivity`、`GclRouter`、`UIManager`、各 `*Activity` 与 `ui/` 目录），把发现的其它用户可见弹窗/页面也补进 `ui-spec.json` 一并重做，不得漏网。

| 页面/模块 | 现有病灶（已核源码） | 重做后的原生形态与功能绑定 |
| --- | --- | --- |
| 底栏与导航壳 | 悬浮玻璃胶囊 `marginEnd=84dp` + 右侧常驻 `tab_search` 圆钮，遮挡内容 | 贴底 5 项通栏；删 `tab_search`；推入页走统一顶栏；返回手势与返回键一致 |
| 游戏首页 | 大幅 MC 壁纸海报 + 白胶囊 + 卡片区被底栏压 | 工具型简洁首页：顶部当前账户行（点头像/昵称进账户切换）；中部当前版本卡（版本名 + 加载器摘要 + 「开始游戏」主按钮，右下小按钮选版本）；下方「已装版本（最多 3 条 + 查看全部）」「常用功能（外观/存档，干净两行入口）」分组；启动状态实时反馈（下载/补 LWJGL 时显示进度条与当前步骤） |
| 版本页 | 三排胶囊式切换、卡片风格杂 | 顶部分段控件（已安装 / 全部或按现有两类）+ 搜索过滤行 + 原生分组列表；点击行进新版「版本详情」；版本右侧更多按钮弹原生底部菜单（启动、模组、存档、卸载确认） |
| 下载页（含搜索） | 下载分类与搜索入口分散、右侧悬浮搜索圆钮职责不清 | 顶部固定原生搜索输入框（点进版本下载即在此搜索，承接原 `tab_search` 功能）；下方原生分组行进入游戏版本、模组、整合包、资源包/光影等真实下载分类（按现有功能项平移，不自行编新分类）；「下载任务」作为右上角或首行入口带真实任务计数 |
| 联机页（tab 3） | 点 tab 弹全屏说明浮层 → 自制 chip → 再点行进旧 `ui_multiplayer` | 直接切到第 4 个 tab 原生联机页；页面内直接呈现真实联机方式分段（陶瓦 / EasyTier 等按现有支持项）与连接参数表单、开关与状态；把联机业务逻辑抽成轻量 controller 供新 View 绑定，**不加载 `R.layout.ui_multiplayer`**；删掉大段「怎么用 1…2…3…」教学文字（保留 1 行必要提示如「首次使用需授权网络权限」） |
| 我的页 | 第一组 8 行长菜单 + 社区与站点大杂烩；返回不刷新账户；底栏压字 | 重排为清晰分组：① 账户卡（头像、昵称、账号类型，点击进账户管理/切换，返回即时刷新）；② 游戏内容（版本下载、下载任务、管理版本、存档、外观与贴图、建筑列表等真实项按 `ui-spec.json` 定稿分组，不堆 8 行长菜单）；③ 偏好与工具（外观、设置、键位布局）；④ 支持（**为爱发电**、关于 GCL）；⑤ 社区与站点（官方 B 站、皮肤站 `https://littleskin.cn` 等少量必要链接收进「关于」或一组不超过 3 行）。底部永不被底栏遮 |
| 外观与贴图页 | 三排胶囊按钮、选中白绿混用、长段说明；「底部固定按钮」实际在 ScrollView 里 | 顶部两行标准 `GclSegmentedView`（按现有真实功能维度分组，不发明新维度）；舞台卡背景用 `bgCard`（不再写死 `0xFF141416`），真实渲染现有 `SkinViewer`；底部固定操作栏（不放进 `ScrollView`，用垂直布局 `ScrollView weight=1` + 底部固定容器）放主按钮与次按钮；文案与真实行为一致；选中态统一黑白灰 |
| 3D 绘制页（`GclPaintActivity`） | root/stage 写死黑底，未选 chip 白字浅色穿帮，注释残留薄荷绿 | 背景与舞台改用主题令牌；工具色板改为干净分组工具栏与底部属性抽屉；未选文字跟随主题；保存/导出按钮用统一主按钮；修好后补绘制逻辑原有单测回归 |
| 世界存档与世界操作 | 旧版裸 FCL 长路径与技术说明；点行直接进文件管理器 | 列表顶部可选版本过滤行（用版本名文字，不裸露 `/storage/emulated/0/FCL/...` 原始路径，路径放「详情」里查看）；点击世界进入**世界详情与操作页**（世界名、所属版本、大小、最后游玩时间；操作只列底层已支持或能安全实现的项：如启动该版本、重命名、备份/导出、删除二次确认；需要管理文件夹时由次级行「在文件中查看」进入新文件页） |
| 版本详情 / 管理版本 | 仍调旧 `UIManager.instance.versionUI.refreshProfile()`、写死黑底圆角 28dp | 干净分组详情（基本信息、已装加载器/模组入口、版本操作）；刷新逻辑改为直接更新本地 `Profile`/回调刷新当前页，不再回调旧 `versionUI` 界面类；背景与圆角走令牌 |
| 设置（合并 4 套） | `GclSettingsPage`、`GclSettingsHomePage`、`GclMoreSettingsPage`、`GclAppearancePage` 四套并存，路由与 `MainActivity.openSettings` 入口不一致 | 只保留 **1 套** `GclSettingsPage` 作为设置总页（分组列出真实设置子项，点击进对应设置子页；外观子页独立但仍共用同一套列表组件与令牌）；`GclRouter.openSettings` 与 `MainActivity.openSettings` 统一指向这一个入口；删除另外重复的总页/更多设置壳类，设置项读写逻辑复用现有配置存储不动 |
| 关于页与开源许可 | 包旧 `AboutPage.contentView`；静态「已是最新发行版」；宣传位写「基于 FCL 1.3.5.3」 | 新建原生 `GclAboutPage`（不再实例化旧 `AboutPage`）：顶部应用图标（原黑白绿图标，不加重绘绿块）、名称 `GCL`、真实版本 `GV1.0.3 (100030)`；列表行/主按钮「检查更新」（点击联网查 GitHub Release，显示进度，结果如实为「当前已是最新版本」/「发现新版本 X」可去下载/「检查失败，请检查网络后重试」）；更新亮点按本版真实改动平实列 3–5 条；分组行：「开源许可」子页、「为爱发电」（同一页）、「GitHub 仓库」、「官方网站」。「开源许可」子页如实列出 FCL、LWJGL、Minecraft 非官方声明及仓库 LICENSE 对应协议链接 |
| 为爱发电（新增） | 原无内置入口 | 见第 4 节专项规格 |
| 账户与登录弹窗 | 旧登录弹窗样式与整体风格割裂 | 微软登录 / 外置登录（LittleSkin 等按现有支持）统一为黑白灰原生圆角弹窗或推入表单；保留原有 OAuth/鉴权调用与业务逻辑，重做视觉容器与输入框样式；皮肤站跳转固定 `https://littleskin.cn` |
| 模组/下载详情与安装配置 | 旧下载列表与弹窗样式残留 | 原生分组信息列表 + 底部主按钮「下载/安装」；加载器版本选择用原生列表单选，不用彩色 chip 墙；进度条用主题色 |
| 键位布局页 | 旧工具页外观与整体不统一（已有拖拽/缩放/保存几何能力） | 保留键位数据读写与拖拽/缩放几何逻辑（`GclKeyGeometryTest` 必须通过），重做外层工具栏、属性面板、保存提示与深浅主题配色 |
| 文件管理 / 文件夹页 | `GclLegacyPages` 包 `GclFoldersUI`，或世界行点进旧文件夹浏览器 | 重写原生文件列表页（或原地清爽重写对应页面）：路径面包屑只显示相对游戏目录的路径（不裸露系统长串）、文件类型小线性图标、文件大小与修改时间、点击预览/打开、长按更多菜单；所有原 `GclFoldersUI` 调用方改到新页 |
| 日志 / 崩溃报告 / 模组更新等弹窗 | 旧 `GclExtrasUI`、模组更新弹窗、崩溃页各自为政 | 统一底部弹窗/对话框组件与全屏推入容器：标题、可滚动正文区、主按钮（复制日志/查看报告/重启游戏按现有真实功能）与次按钮；`GclExtrasUI` 等旧壳不再被新代码引用 |
| 插件/扩展页 | `GclPluginsPage` 点行跳 `https://github.com/FCL-Team`（外项目死链感） | 若该功能对 GCL 无真实可用插件源则**移除该入口**；若保留本地扩展能力，改为诚实的中文空态/本地列表说明，不再跳 `FCL-Team` |

### 3.1 旧 UI 类清理纪律
1. 先画引用清单：扫描 `FCL/src/main/java/com/tungsten/fcl/ui/`（约 50 个 kt/java 文件）与 `gclui/GclLegacyPages.kt` 里所有外部引用点，列成「类名 → 业务逻辑可否复用 / 纯 UI 可删 / 工具常量需抽出」三列，落任务目录 `_scripts/legacy-ui-audit.tsv`（过程文件放任务目录，不进 git 源码目录）。
2. 新页面按模块逐批接管路由；每接管一批，编译 + 跑相关单测，确认没有新代码再 import 对应旧 `ui` 类。
3. 纯工具/接口/常量类（被下载、版本、设置读写等非 UI 逻辑引用的）先原样移到非 UI 工具包并全局改 import，再删纯界面类与不再被任何 layout/代码引用的旧 XML。
4. 删文件用 `git rm <明确路径>`（或先显式记录清单再删），**禁止 `git add -A` / `git add .`**。注意 DESKTOP 有 360 可能拦空目录删除：文件删除与 git 跟踪清理以 `git status` 为准，残留空文件夹不影响编译，不为此强杀安全软件。

---

## 4. 内置「为爱发电」专项规格（最终口径）

### 4.1 页面与入口
- **主入口**：「我的」页独立「支持」分组第一行（或唯一行组），标题「为爱发电」，右侧 chevron，无红点、无徽章、无动画吸引点击。
- **次级入口**：「关于」页底部放一行同名入口，指向同一个 `GclSupportPage`。
- **页面布局**（新建 `GclSupportPage.kt`，原生 inset-grouped 列表，预估 130–180 行 Kotlin，复用 `GclKit`/`GclUi` 行构建器）：
  1. 顶部说明（`bgPage` 上普通正文 `15sp` 次文字色）：
     「GCL 由爱好者维护，所有功能免费开放。如果它帮到了你，可以通过爱发电支持后续开发与维护。」
  2. 分组卡片 1：单行「前往爱发电」＋右侧外跳小图标。点击后用 `Intent.ACTION_VIEW` 调系统浏览器打开 `getString(R.string.gcl_afdian_url)`（若系统无浏览器可用或跳转异常，回退项目现有 `WebActivity`）；不做强制内置浏览器锁死。
  3. 分组卡片 2（组标题「一起维护」）：
     - 「给 GCL 点 Star」→ `https://github.com/GCLTeam/GCL-MC`
     - 「参与代码贡献」→ `https://github.com/GCLTeam/GCL-MC/blob/main/CONTRIBUTING.md`（M2 同步在仓库根新增这份简洁真实的中文 `CONTRIBUTING.md`）
     - 「报告问题或建议」→ `https://github.com/GCLTeam/GCL-MC/issues`
  4. 底部脚注（`12sp` 次文字居中或左对齐）：
     「赞助完全自愿，不解锁任何功能，也不影响游戏下载、更新与联机。」

### 4.2 明确不做（红线）
- **不内置微信/支付宝收款码图片**，不在线拉取收款码，不做收款码缓存（彻底规避码过期与换码需重发 APK 的问题）。
- 不做赞助人名单/排行榜；不弹任何启动赞助窗或更新弹窗广告；不在主页放募捐横幅。
- 不引入支付宝/微信支付 SDK 或第三方捐赠库（如 2017 年停更的 AndroidDonate）；不申请任何额外存储或支付权限；不加统计埋点。
- 赞助不解锁皮肤、版本、光影或任何功能。

### 4.3 爱发电链接交互流程（S 指定：到时候执行 AI 再问、帮开通）
- 配置存放：默认 `FCL/src/main/res/values/strings.xml` 一处新增 `<string name="gcl_afdian_url" translatable="false"></string>`（避免多语言配置不一致）。
- **空值行为**：`gcl_afdian_url` 为空时，「我的」与「关于」页的「为爱发电」行**自动隐藏**（不显示一行点了没反应的入口）。单元测试覆盖：URL 为空则入口可见性为 `false`；URL 非空且为合法爱发电官方域名则可见。
- **强制触发询问点**：执行到 **M2 收尾（准备出给 S 看实拍的 APK 之前）**，执行 AI 必须停下向 S 提问（白话）：
  - 「您的爱发电主页链接现在有了吗？请直接发完整链接；如果还没开通，我现在帮您打开爱发电官方页面，协助您开通，注册信息由您本人填写。」
  - 若 S 提供链接：AI 校验域名属于爱发电官方域名（如 `afdian.com` / `afdian.net` 及其官方跳转，访问核验以官方站点为准，警惕第三方假入口）、HTTPS 可访问（HTTP 200 或正常登录前跳转）、页面创作者昵称与 S 核对无误后写入 `gcl_afdian_url`。
  - 若 S 答「未开通」并要求协助：AI 用浏览器打开爱发电官方站点（官方公开渠道曾公布 `https://afdian.net`，先核对官方域名再打开），引导 S 点击「成为创作者」；**账号注册、密码、手机验证码、实名认证、收款账户绑定全部由 S 本人在浏览器窗口中填写完成**，AI 只看公开页面结构协助指路，不替 S 收验证码、不记录密码与证件。开通完成后向 S 索取生成的创作者主页链接并做上述核验。
  - 若 S 表示「本轮先不弄爱发电」：保留空串与自动隐藏逻辑继续做完其它验收，但**必须在 Gate C 汇报里明示「本包未启用爱发电入口（S 决定暂缓）」**；绝不允许写假链接蒙混。

---

## 5. 官网 `website/` 重做规格

### 5.1 开工保护
- 当前 F 盘工作区 `website/index.html`（22,652 B）是前任未提交草稿，里面有全 0 SHA、假大小、`href="#download"` 假下载按钮和未发生的测试结论注释。动工前先原样复制备份到任务目录 `_backup/website-index-draft-22652B.html`，再开始重写；该草稿**不得直接提交进 main**。

### 5.2 视觉与版式
- 风格：浅色为主的干净产品页（背景 `#F5F5F7` 与白卡分区、文字 `#1D1D1F`、次文字 `#6E6E73`、发丝分割线 `rgba(0,0,0,0.08)`；链接可用克制系统蓝如 `#06C` 仅用于文字链接，**不做蓝紫渐变背景、不做发光阴影、不做毛玻璃叠层**）。颜色字面量只集中在 `:root`，符合 Hallmark `modern-minimal` 与 sloplint 规则。
- 字体：纯系统字体栈（`-apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif`），不拉外部字体 CDN；等宽数字用于版本号与 SHA（`ui-monospace, SFMono-Regular, Menlo, monospace`）。
- 页面区块顺序：
  1. **顶栏**：左侧 GCL 字标（文字或简洁矢量字标，不画劣质 G 图标）；右侧锚点导航「功能 / 界面 / 下载 / 常见问题」+ GitHub 链接 + 小号主按钮「下载」（**直接下载正式 APK**）。移动端 760px 以下收为菜单按钮，JS 展开/收起菜单、Esc 关闭、点击链接后收起。
  2. **首屏 Hero**：
     - 标题：「在手机上运行《我的世界》Java 版。」（给 `《我的世界》` 包 `<span class="nowrap">`（CSS `.nowrap { white-space: nowrap; }`），并通过实测验证桌面 1440/1024 与手机 390 宽度下**书名号绝不拆开**，不出现「《我 / 的世界》」）。
     - 副标题：一句平实话（「开源免费的 Minecraft Java 版安卓启动器，支持多版本、模组与联机。」具体能力描述对照代码核实后写，不吹未核实数字）。
     - 按钮区：主按钮「下载 GV1.0.3」`href` **直接指向正式 Release 的 arm64 APK 直链**（满足「官网直接下载」）；旁边次级文字链接「选择其他版本与架构」锚点跳 `#download`。
     - 按钮下一行真实小字（由回填脚本写入标记区）：如 `GV1.0.3 · 约 XX.X MiB · arm64-v8a`；`arm64-v8a` 包 `.nowrap` 防孤行。
     - 配图：一台干净细边框手机框放 **新版首页实拍截图**（`shots/home.jpg`），不再嵌旧绿色 UI 图。
  3. **界面预览 `#ui`**：6 格 **全部放新版实拍手机图**（首页、版本、外观与贴图、联机或我的、3D 绘制、关于/设置，共 6 张图，删掉前任第 6 格「官网之外的延伸」纯文字凑数卡）。桌面 3×2（`repeat(3, minmax(0,1fr))`）、平板 2×3、手机 2 列或 1 列自适应，比例统一 `660×1173`、圆角 12px。点击任一张用原生 `<dialog>` 放大看原图，支持 Esc 与点击遮罩关闭。标题与说明只写真实界面特性。
  4. **功能与下载 `#download`**：
     - 3–4 张简洁功能卡：多版本与加载器支持、LWJGL 3.3.3 自动补齐与镜像校验、ABI 匹配更新与完整性校验、外观与联机。文案不出现「基于 FCL 1.3.5.3」主卖点句。
     - 下载卡片（内容由回填脚本生成在 `<!-- RELEASE_META:START -->` 与 `<!-- RELEASE_META:END -->` 标记之间）：主推荐 `arm64-v8a`（大多数现代手机）真实下载链接、真实 MiB 与精确字节数、完整 64 位 SHA256、「复制 SHA256」按钮（JS 复制后按钮文字短暂变「已复制」，1.5s 恢复）；次级 `x86_64` 模拟器/部分平板包链接（若正式 Release 有对应资产按真实资产填）、完整 `SHA256SUMS.txt` 链接、GitHub Release 页面链接。附一句「多数近三年手机选 arm64-v8a」。
  5. **常见问题 `#faq`**：3–4 条 `<details>`：arm64 与 x86_64 怎么选；存档与版本文件放在哪里（如实说明：为兼容旧版数据，数据目录名沿用 `FCL`，升级不会清空存档）；启动崩溃先查什么；GCL 是否收费与如何支持（一句平实提及「GCL 免费开源，可在应用内『我的 → 为爱发电』自愿支持作者」，Gate A 给 S 看官网原型时可一并确认）。删掉预先写好的「已完成模拟器长测」假注释/假陈述。
  6. **页脚**：GitHub 仓库、官方 B 站、皮肤站 `https://littleskin.cn`、开源许可证说明与上游署名（如实写明 GCL 基于开源项目发展、感谢 FCL 与 LWJGL 等开源项目，附对应仓库/许可证链接——开源署名义务放页脚和许可区，不放宣传标题）。
- **交互 JS**：原生 JavaScript 直接内联一小段 `<script>`（约 60–100 行，避免外置 js 在 CI zip 或 gh-pages 同步时漏拷）。只做：移动菜单开关、`<dialog>` 截图查看、SHA 复制、CSS 平滑滚动（`scroll-behavior:smooth` + `scroll-margin-top:72px`）。零追踪脚本、零第三方 JS 库、零外部 CDN 依赖。

### 5.3 真值自动回填脚本
- 新增脚本（放仓库现有脚本目录，先看仓库是否已有 `tools/` 或 `scripts/` 目录；并核对 CI 打 `GCL-website-gv1.0.3.zip` 的打包范围，确保脚本不会混进网站 zip）。
- 输入：正式 Release 的 `arm64-v8a` APK 本地文件路径（先从 GitHub Release 下载回本地核对过的包）与发布说明测试统计来源。
- 自动做：检查文件前 4 字节为 `PK\x03\x04`、计算精确字节数与 SHA256 → 替换 `index.html` 标记区内容（下载链接、版本、MiB、字节、SHA、测试环境真实说明）→ 断言：SHA 为 64 位 hex 且不是全 0、HTML 中不再出现 `82135541` 或 `82.4 MiB（82135541 字节）`、无 `待填`/`TODO` 字样。退出码非 0 即视为门禁失败，不许手改糊弄。

---

## 6. 成熟项目工程标准与测试

### 6.1 代码结构收敛
- 保留包名 `com.tungsten.fcl.gclui` 存放新原生页面，避免大面积包名重命名炸 manifest 与反射；但清理内部死类。
- 组件收敛：只维护一套设计令牌（`GclTheme`）+ 一套列表/分组/按钮构建工具（`GclKit`/`GclUi`）+ 分段控件（`GclSegmentedView`）+ 开关（`GclSwitch`）+ `GclPushPage` 底部固定栏支持。`GclPushPage` 的底部固定栏用最简单的垂直 `LinearLayout` 结构（内容 `ScrollView` 设 `layout_weight=1`，底部操作栏作为其下方兄弟 View），不靠悬浮 overlay 遮内容。`GclPushPage` 同时支持 `backText` 真实显示。
- 删掉 `if (changed || true)` 等恒真废条件；清理未用 import、被注释的旧代码块、过时注释、无意义调试 Log。
- 不引入第三方 UI 框架/组件库、不引入 Compose；列表项优先用标准 `LinearLayout`/`FrameLayout`/`TextView`/`ImageView`/`ScrollView` + 圆角 `GradientDrawable`（颜色取自 `GclTheme` 令牌）构建，避免 Canvas 手搓假按钮导致文字裁切与触控热区不准。长中文或英文版本号测试 ellipsize 与换行边界。

### 6.2 单元测试与回归（CI 同款）
- 先看 `.github/workflows/` 里现有 CI 实际执行的 Gradle 任务名（此前记录为 `:FCL:testFordebugUnitTest` 与 `:FCL:assembleRelease`，以 workflow 文件实际内容为准），跑通后再推。
- 必补/保留的回归断言（用项目现有测试框架风格写最小测试）：
  1. `GclUpdateRules`：`GV1.0.3` 比较序列大于 `GV1.0.24`（100030 > 100024 映射不回归）。
  2. 设置路由收敛：`GclRouter.openSettings` 与 `MainActivity` 设置入口指向唯一 `GclSettingsPage`（用路由映射表/目标类断言，不依赖黑盒目测）。
  3. 爱发电 URL 配置与入口可见性：空串隐藏、合法官方域名 https 链接显示、非 http(s) 非法串拒绝显示；外链域名白名单常量测试。
  4. 版本号不变断言：版本名 `GV1.0.3`、versionCode `100030`（如现有测试已有断言则确认通过）。
  5. 键位几何 `GclKeyGeometryTest` 原有用例全过；LWJGL 3.3.3 映射与 ABI 选择原有测试全过。
  6. 主题令牌对比度检查（纯函数测试）：浅/深两套主文字与背景对比度均 >= 7，保证双主题都清晰可读。

### 6.3 开源协作文件（配合「让他人可以为爱发电」）
- 仓库根新增 `CONTRIBUTING.md`（中文简洁版，1–2 页）：开发环境（JDK/Gradle 版本以仓库实际配置为准）、构建命令、模块地图（新 UI 在 `gclui`，业务底层在哪）、提交信息规范（`feat/fix/docs/refactor:`）、如何提 Issue（附机型、安卓版本、游戏版本、崩溃日志路径）、PR 前必须跑哪些测试、界面改动需附实拍截图。不抄长篇模板套话。
- 检查根 `README.md` 若已有则只修过时的版本号/截图口径，不推倒重写无关段落。

---

## 7. 验收指标与长测防作弊规则

### 7.1 测试现场干净隔离（L122222）
- 现场已核实事实（2027-01-02 17:00 前只读核查）：
  - L122222 **在线**，雷电模拟器 index 0 在线，包名 `com.gcl.launcher`，当前装的是 `GV1.0.24 (100024)`。
  - 旧自动管线 `E:\GCL-test\gv103-auto\run-pipeline.ps1` 已在 `2027-01-02 16:24:13` 以 `baseline-timeout`（7 小时）主动退出；GV1.0.24 基线在 44 秒后（16:24:57）才收表 `done=true`。核查时无 `run-pipeline.ps1` / `run-soak.ps1` 在跑。`pipeline.lock` 是残留文件（0 B，进程退出文件锁即释放），不要看到 lock 文件就以为管线在跑，也不要不查进程就强删。
  - `gv103-auto` 本地残留 APK（83,230,144 B，SHA256 `d29fad6a…`）与 `apk-source.txt` 指定包（83,229,716 B，SHA256 `5c6ca4f6…`）不一致。**不要复用 `gv103-auto` 目录跑本轮重做包，更不要运行旧 `run-pipeline.ps1`（它会去拉旧 916dac4 包）**。
  - 基线 `gv1024-soak/main` 第 225 轮时间跨了约 14h41m（疑似休眠/停滞），目录必须保持只读不污染。
- **本轮测试一律用新目录**：
  - 走查目录：`E:\GCL-test\gv103-redo\walkthrough`（证据同步拷回 F 盘任务目录 `evidence/gate-b/` 与 `evidence/release/`）。
  - 长测目录：`E:\GCL-test\gv103-redo\soak`。
  - 脚本：把现有 `run-walkthrough.ps1` 与 `run-soak.ps1` 复制到任务目录 `_scripts/` 审查后改副本，参数指向新目录与本轮 M2 CI 的 APK 下载地址和 SHA，部署到 `E:\GCL-test\gv103-redo\` 下运行。**不修改、不重启旧 `gv103-auto` 管线**。
- L122222 已有「熄屏保豆包守护」交流电防睡配置；跑长测前确认电源为交流电（AC）接入、机器不会进入系统睡眠（用 `powercfg /query` 只读确认 AC 睡眠超时为 0，不擅自改 DC 电池参数）。
- 长任务启动用 `Start-Process powershell.exe`（PS5.1 独立进程）并记录 PID 到测试目录 `run.pid`，避免切执行环境杀掉进程。
- L122222 上用 `adb -s 127.0.0.1:5555`（或测试脚本已验证的设备序列号；该机 `adb devices` 有 `emulator-5554` 与 `127.0.0.1:5555` 两个条目，先确认哪个对应 index 0 且与脚本一致，别装错实例）。旧 ADB 在 PowerShell 里 `exec-out screencap -p > file` 会失败产出 0 B 文件：截图沿用测试脚本里已验证的二进制重定向方法（或 Python `subprocess.run(..., stdout=file)` 二进制写文件），不用 PowerShell 重定向接二进制流。

### 7.2 走查必过项（Gate B 提交给 S 的证据）
- 安装成功，`versionName="GV1.0.3"`、`versionCode=100030`。
- 底栏贴底、5 项等宽、无右侧外挂搜索圆钮；浅/深两套主题下首页、版本、下载（含搜索框）、联机、我的均无黑底穿帮、无文字裁切重叠、最后一行不被底栏遮挡。
- 搜索：在「下载」页顶部搜索框输入内容能真实过滤版本/下载项。
- 外观页：顶部两行标准分段，底部操作按钮在页面滚动前后都固定在屏幕底部可视区；选中态全黑白灰无绿胶囊。
- 我的页：合并分组清晰，新建/切换测试账户返回后头像昵称立即刷新（不破坏用户现有账号，测试用临时测试账户或先记录再恢复）；「为爱发电」入口在已填真实链接时可见且点击跳到正确链接，链接未配置时隐藏（如实标注）。
- 联机页：点「联机」直达原生联机界面，无二次跳转旧 `ui_multiplayer`，布局校验无 `R.layout.ui_multiplayer` 引用。
- 关于页：显示 `GV1.0.3 (100030)`；「已是最新发行版」静态胶囊已不存在；点击「检查更新」出现真实加载态并返回真实结果（未打正式 `gv1.0.3` tag 前如实显示查询到的真实 Release 对比结果，不许谎报当前已是最新正式版）；开源许可子页含 FCL/LWJGL 署名。
- 全部旧壳对应页各至少 1 张实拍图（设置合并后页面、3D 绘制、世界列表与世界详情、文件页、键位页、登录弹窗、日志/崩溃弹窗），证明没有新旧两套皮肤拼接。

### 7.3 长测通过硬标准（满 312 分钟目标，不得低于 300）
- 跑的是 Gate B 经 S 批准的 **同一个 APK SHA256**（开始长测前把 APK 字节数与 SHA256 写入 `tested-apk.txt`）。
- `summary.json`：`done=true`，`totalSpanMinutes >= 300`，`versionName="GV1.0.3"`（以脚本实际记录字段为准），`totalFatal=0`、`totalAnr=0`、`totalNativeCrash=0`（`totalProcessDead` 若非 0 必须逐条查原因，异常被杀不许放过）。
- **防休眠指标**：自写校验脚本解析 `soak.csv` 每轮开始与结束时间，计算相邻轮间隔与单轮耗时：`maxGapMinutes <= max(10.0, 5 * medianCycleMinutes)` 且不存在单轮起止时间跨度比自身 `elapsedMinutes` 多出 15 分钟以上的停滞段；脚本输出 PASS/FAIL 落盘 `soak-gap-check.json`。
- 落点命中率：`saves` 与 `look`（或对应实际键名）命中率均 `>= 0.95`。
- **人工 Read** 15 秒与 30 秒游戏截图确认进入 Minecraft **1.21.7** 游戏世界画面（不是主菜单、不是黑屏、不是启动器封面），且游戏相关 fatal 为 0。
- 长测过程中严禁对 index 0 点击、装包、切分辨率、`force-stop`；若发现真 bug，必须最小修复 + 补回归断言 + 新 CI 包 + **重跑走查并重新跑满 >=300 分钟长测**（若 UI 视觉因此变化，先补发差异截图给 S 确认）。

---

## 8. 分阶段执行与三次 S 把关

### M0 接手与现场保护（不写业务代码）
1. 读 `AGENTS.md` → 本正本 → `STYLE-LOCK.md` → 任务目录 `STATUS.md`；跑 `graphite_scan.py`（BLOCK 必须为 0，存量 WARN 只记录不擅清）。
2. 用 `manage_environment(action="list")` 查 L122222、DESKTOP、vm 在线状态；切 L122222 只读确认没有正在运行的 `run-soak.ps1`/`run-pipeline.ps1` 进程或正在跑的长测。若有别的任务正在占用模拟器 index 0，停手报 S，不抢机器。
3. 在 vm 用已登录 `gh api repos/GCLTeam/GCL-MC/...`（匿名调 api.github.com 已遇到 403 限流，别用匿名）核对 `main` 最新 commit、分支与 tag；若 `main` 已前进或有他人新提交，先向 S 说明基线变化，默认基于最新远端 `main` 切工作分支 `feat/gv1.0.3-redo`。
4. DESKTOP 工作树保护：`website/index.html` 草稿备份到任务目录 `_backup/`；本轮文档与后续代码分开提交；任何时候禁 `git add -A`。
5. 在 DESKTOP F 盘切本地分支 `feat/gv1.0.3-redo`（基于核实的远端 `main`，若 F 盘仓库直连 GitHub fetch 超时，走 vm `git bundle` → CDN 上传 → DESKTOP 下载 `git fetch` 流程）。将 `AGENTS.md` 与本正本计划显式 `git add AGENTS.md docs/GV1.0.3-重做计划.md` 提交为 `docs: 锁定 GV1.0.3 重做计划`，用 bundle 经 vm 推送到远端分支 `feat/gv1.0.3-redo`。这样后续在 L122222 或 vm 上的 AI 直接从 GitHub 分支也能读到本计划（跨机一眼看到）。

### M1 可交互原型 + Gate A（S 第一次把关）
1. 原型源放 F 盘任务目录 `prototype/`；渲染截图放纯 ASCII 系统 TEMP 目录，Edge 用 `C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe` 无头模式 + 独立 `--user-data-dir`。
2. 先写 `prototype/ui-spec.json`：列出所有重做页面的 id、标题、返回文案、分组数组与每行标题/图标名/动作类型（与 M2 Kotlin 共用核对基准）。
3. 写真实 HTML/CSS/JS 可交互原型（单页多视图切换，别做成静态死图）：
   - 深浅主题切换按钮，两套截图都给 S 看。
   - 5 个底栏 tab 可点击切换；推入页可点进并点返回（返回文字按 spec 正确显示）；底栏贴底且与 spec 结构一致（无右侧圆钮）。
   - 外观页两行分段可切换 + 底部按钮固定不随滚动消失；联机页直接可操作表单；设置页分组可进子页；关于页可演示检查更新三种状态（注明「原型交互演示」，不进正式 App）；「为爱发电」页完整展示说明、爱发电跳转、Star/贡献三行与脚注。
   - 官网首页 + 下载区 + 6 格界面占位框原型也一并做进 `prototype/site.html`，连同 App 原型一起过 Gate A，免得官网留到最后才第一次给 S 看。
   - 列表内容由 JS 读取 `ui-spec.json` 渲染，保证预览行数与 spec 一致。
4. 用 Edge 无头渲染截图（手机比例如 390×844 CSS 像素，含底栏与顶栏；超一屏的页面另出「滚到底」截图证明最后一行不被底栏压；官网出 1440/390 两宽截图）。代理用 `Read` 逐张目检，淘汰有重叠、裁切、圆角混乱、彩色残留、假海报风的稿子。
5. 读 ui-check SKILL.md 按其流程审计原型界面。
6. 更新 `HANDOFF.md`（写明 M1 已完成、原型路径、spec 路径、Gate A 待 S 审），**停下向 S 汇报并展示关键原型图**。
   - S 提意见 → 只改原型重截，直到 S 明确说「原型过 / 按定稿做」。
   - 未获 S 明确点头，**不得开始写正式 Kotlin UI**。

### M2 Kotlin 全量重写 + 官网重写 + CI
1. 按 Gate A 定稿与 `ui-spec.json` 实现全部原生 Kotlin 页面（范围见第 3 节表），收敛 `GclTheme`/`GclKit`/`GclUi`/`GclSegmentedView`，给 `GclPushPage` 加底部固定栏支持并修 `backText` 显示逻辑。
2. 处理联机 controller 解耦、账户切换回调刷新、关于页真实检查更新、开源许可子页、新文件/日志/键位/弹窗视觉；按第 3.1 节清理无引用旧 UI 类与布局（分批编译验证）。
3. 完成「为爱发电」页与入口自动隐藏逻辑；**走到这里必须向 S 询问爱发电链接，或协助 S 开通（S 本人填注册信息）**，核验后填入 `gcl_afdian_url`（或按 S 决定暂缓并保持隐藏）。
4. 重写官网 `website/index.html` 视觉与交互（下载链接与 SHA 用 `<!-- RELEASE_META:START -->` / `<!-- RELEASE_META:END -->` 标记结构，预发版预览阶段写「发布时自动生成」且不写假数字、不写已完成长测；长测后用 M3/M4 实拍替换正式 shots），写真值回填脚本与 `CONTRIBUTING.md`。
5. 补第 6.2 节单元回归断言，跑 CI 同款单测与 `assembleRelease`；把代码按逻辑拆成干净的几笔 commit（显式 `git add <文件列表>`），用 bundle+CDN+vm 推到远端 `feat/gv1.0.3-redo`，确认 GitHub 分支 CI 单测和 `assembleRelease` 全绿，拿到 x86_64 测试 APK 与 arm64 APK 的产物信息。

### M3 模拟器安装走查 + Gate B（S 第二次把关）
1. 切到 L122222，在 `E:\GCL-test\gv103-redo\walkthrough` 部署审查改好的走查脚本与新 APK（不碰 `gv1024-soak/main` 基线与旧 `gv103-auto`）。
2. 跑第 7.2 节全部走查项，输出 JSON 与截图；代理逐张 `Read` 检查浅/深主题、滚动底部、按钮固定、返回文字、所有旧壳页面无拼接。
3. 写自动核对脚本把走查实际页数、关键行数与 `ui-spec.json` 对照，确认无「实现比定稿少行/多行未审」。
4. 证据复制到 F 盘任务目录 `evidence/gate-b/`，更新 `HANDOFF.md` 与 `STATUS.md`，**停下向 S 展示关键模拟器实拍图并汇报走查结果**。
   - S 说「实拍过」→ 才允许进入 M4 长测；S 指出 UI 问题 → 改代码、补回归测试、重推 CI 拿新包、重跑 M3 走查，再交 S 看。

### M4 严格长测（312 分钟目标）与发版候选准备
1. 确认 L122222 用交流电供电且防睡有效，记录 Gate B 通过包的 SHA256 到 `E:\GCL-test\gv103-redo\soak\tested-apk.txt`。
2. 用 `Start-Process powershell.exe` 启动独立长测进程，参数 `-TotalMinutes 312`（或等价目标），结果落 `E:\GCL-test\gv103-redo\soak\main`。切环境前确认进程已脱离工具托管。
3. 长测期间可做不碰模拟器的准备工作（QQ 本地公告原文 md、`docs/releases/gv1.0.3.md` 除统计外的真实改动说明、证据整理脚本），**不得预写长测通过结论，不得动模拟器进程**。若长测中需要换窗接续观察，按 dev-kit 写阶段 `HANDOFF.md` 记录长测 PID 与目录，S 可另开窗接续只读观察（不新开抢机器任务）。
4. 长测结束后运行第 7.3 节全部检查（含 `soak-gap-check.json` 防休眠校验、0 fatal/ANR/nativeCrash、落点率、人工 Read 15s/30s 游戏画面截图确认 1.21.7）。任一不过，修 bug 后回到 M2/M3 重走并重跑满长测，不得拿旧包数据顶替。
5. 若长测包与 Gate B 包代码完全一致，M3 实拍即为正式版实拍：选出 6 张代表截图，按 `660×1173` 生成 JPEG 替换 `website/shots/` 对应 6 图（确保 HTML 引用一一对应，不混进旧 `GV1.0.21` 图），填入真实测试环境说明，跑官网 `sloplint --genre modern-minimal` 至 **0 FAIL** 并用 Edge 渲染 1440/1024/390 三宽预览图目检（确认《我的世界》不断书名号、`arm64-v8a` 不孤行、无横向溢出）。

### M5 Gate C（S 第三次把关）与正式发版
1. 先 Read `dev-kit/references/precheck.md` 与 `scripts/precheck.py` 确认参数，跑 `precheck.py <目标目录> --deliver` 确保 **BLOCK=0**；写好 `EVIDENCE.md` 四行（产物/验证/证据「路径 @ 字节数」/未验证，未验证行先写 arm64 物理手机未实测等），并用 Python 脚本核对证据行每个文件存在且字节数完全相等。
2. **向 S 提交发版终审**：公文体简明列出改动亮点、CI 运行编号与结果、走查结论、长测分钟数与最大单轮间隔、0 崩溃与落点率、15/30s 游戏画面确认、sloplint 0 FAIL、precheck BLOCK=0、爱发电链接核验结果、关键截图与 arm64 未实测声明。
3. **只有 S 明确回「发」（或明确同义发版指令）后才执行下面步骤**：
   - 推荐发布顺序（保证官网提交时 SHA 必为真值）：
     a) 把不含假 SHA 的代码与官网结构合入并推送远端 `main`（用 vm `gh` 或 bundle 中转，禁强推覆盖他人提交；若远端 main 有新提交先合并/rebase 并重新确认 CI 绿，若代码改动影响 APK 包需重出包复验）。
     b) 确认 `docs/releases/gv1.0.3.md` 真实测试统计已回填并推送 main，打 tag `gv1.0.3` 并推送触发 tag CI；等 tag CI 全绿生成正式 Release。绝不移动任何已存在 tag（尤其桌面 `v1.8.3`）。
     c) 从 GitHub Release 回下正式 `arm64-v8a` APK 与 `SHA256SUMS.txt`，核对 PK 头 `50 4B 03 04`、精确字节数、SHA256 三方一致。
     d) 运行真值回填脚本更新 `website/index.html` 标记区；显式 `git add website/index.html website/shots/...`（按实际改动文件列全）提交并推 main，**不碰 `website/patches/`、`website/buildings/`**。
     e) 在 vm 用 `git worktree` 检出 `gh-pages`，**只覆盖根 `index.html` 与 `shots/` 下对应的 6 张图**，绝不碰 `patches/`、`buildings/`；推送 `gh-pages`。
     f) 解开 CI 产出的 `GCL-website-gv1.0.3.zip` 核对内部目录结构，按原结构用新官网文件重打 zip，上传覆盖正式 Release 同名资产（vm `gh` 版本旧不支持 `--clobber` 时先删同名 asset 再上传，先查 `gh release upload --help`），回下校验字节数与 SHA。
     g) 线上验证（加防缓存 query）：`https://gclteam.github.io/GCL-MC/` HTTP 200、HTML 含正式真 SHA 且非全 0、首屏下载按钮 `href` 指向真实可下载的 arm64 APK（curl -I 验证 200/302 到有效资产）、6 张 shots 图均 HTTP 200、`patches/patch.json` 与 `buildings/index.json` 仍 HTTP 200 未损坏。
4. 更新最终 `EVIDENCE.md`（补齐正式 Release、APK 字节/SHA、线上验证结果并脚本核字节）→ `precheck.py --deliver` 再跑一次 BLOCK=0 → 更新任务 `STATUS.md`、`HANDOFF.md` → 更新 `F:\GRAPHITE\00_INDEX_索引\` 下当日最新未完成清单（勾销已完成项，arm64 物理机实测等未做项保留为未完成）→ 更新 `00-项目状态.md` GCL 行 → 依次运行 `graphite-docs.ps1` 与 `graphite-lint.ps1`（非 0 退出码按脚本说明处理；存量 `f-bloat` FAIL 如实记录，未获 S 批准不删他人 node_modules）。
5. 更新 GCL 长期记忆前先 `memory(action="list")` 获取真实 `memory_id` 再 `revise`（禁止编造 memory_id）。最后一次性用公文体向 S 汇报：改动与亮点；验证证据（CI 编号、走查、长测分钟与最大间隔、sloplint/precheck 结果）；arm64 未实测诚实声明与未验证项；仍未实现计划项；末尾附 P0/P1/P2 分数（0–100，口径写清 100 代表什么）。

---

## 9. 环境、网络与工具速查（保留已核实事实）

- **三台环境**：
  - DESKTOP-5J65LC8（Windows，PowerShell 7.6.4）：挂 F 盘 U 盘正本（exFAT），`F:\GRAPHITE` 在这台机上；本机时钟写文档用 `Get-Date`。DESKTOP 直连 `github.com:443` 超时，但可下 `aka.doubaocdn.com`。
  - L122222（Windows，PowerShell 7.6.4）：测试机，**没有 F 盘**；测试盘 `E:\GCL-test\`；模拟器雷电 index 0；ADB `D:\shandian\SDPlayer\adb.exe`。当前在线。
  - vm（Linux 云主机）：已登录 `gh`（用户 GCLTeam），远端查询/推送/CI/Release 走这里；`/home/user/gcl-cache/` 下有历史辅助脚本 `gh_release_api.py` 与 `dl_art.py`，调用前先读源码确认参数。注意 vm 时钟可能与 Windows 差数小时，**写 GRAPHITE 文档时间只信 DESKTOP 的 `Get-Date`**。
- **跨机 git 同步惯例**：在持有提交的一侧 `git bundle create <文件> <分支范围>` → 用 `FileBatchUpload`（若 F 盘 exFAT 文件上传报错，先复制到系统 TEMP 再上传）拿 CDN URL → 另一侧 curl 下载后 `git fetch` → 有 `gh` 权限的 vm 负责 push。不要在 DESKTOP 反复直连 github.com。
- **F 盘 exFAT 工具坑**：`Write` 工具在 F 盘报 `system_error=87`（会留 0 B 空文件，改用 PowerShell `[System.IO.File]::WriteAllText` / `AppendAllText` UTF8 写入）；`Read` 直读 F 盘图片报 `EXPORT_FILE_FAILED`（先复制到 TEMP 再 Read）。文本 `Read` 正常。给 S 展示图片用 `<RichMediaCard>`（多环境本地路径带对应 `env_id`）。
- **仓库与目录**：
  - 仓库正本：`F:\GRAPHITE\60_WORK_工作区\Codex\GCL-MC`（当前本地分支 `feat/gv1.0.3` 在 `916dac4c395556cccf1e6b06e33a61ec7d20cf58`；`versionName="GV1.0.3"`、`versionCode=100030`）。
  - 任务目录：`F:\GRAPHITE\60_WORK_工作区\Codex\GCL-GV1.0.3-全量整改`（原型源 `prototype/`、过程脚本 `_scripts/`、草稿备份 `_backup/`、正式证据 `evidence/` 放这里，别把临时截图和 apk 散进 git 仓库源码目录）。
  - 官网预览脚本参考：任务目录 `_scripts/cdp_shots.mjs`；Edge 路径 `C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe`。
  - Python：`F:\GRAPHITE\60_WORK_工作区\Codex\_py313\python.exe`（带 Pillow，运行加 `-X utf8`）。
- **历史已验证哈希备查（仅作历史事实，不是本轮发布包）**：
  - 旧候选 `916dac4` CI x86_64 APK `GCL-GV103-DEAI-x86_64.apk`：83,229,716 B，SHA256 `5c6ca4f63275b14f9f6208862a24f58d31b197db1112951e80ea143617bb8ac8`（CI artifact `18412529220` x86_64 / `18413039106` arm64；下载 CDN 链接 `https://aka.doubaocdn.com/s/tO7PpsGmBn`）。**本轮重做后的正式包必须重新构建，绝不拿这个旧包冒充当重做成果。**
  - 桌面 `v1.8.3`（tag 指向短哈希 `31a558e`，Release id `506680317`，CI `53168137375` success）：
    - `GCL-Desktop-1.8.3-x64.msi`：92,053,504 B，SHA256 `8b219c69ac3ab9e067567448f1609722b070ddb64bb232b8c7fda60e40f11fb4`
    - `GCL-Desktop-1.8.3-x64-portable.zip`：118,471,571 B，SHA256 `85aacdf1fdb77b70bdf4004de98c5b3200c35a0e838b007c7f40b789043aad57`
    - `GCL-Desktop-1.8.3-arm64.dmg`：98,291,614 B，SHA256 `c4ddf0d02290d68c416d9aa40b2fd80ab31c8da06e9adfe48738138d9e0a44e5`
  - 线上 `gh-pages` 动工前核实值：`deef8151593ab809fa3fc1ac2b1f81147b975037`（仍是 GV1.0.24 官网）；tag `gv1.0.3` 在核实时不存在。GCL 守夜定时任务已不存在，只有无关的「介质回读校验提醒」定时任务在运行，**绝不动它**，也不重建守夜 cron 抢发版。

### sloplint 速查
在 `.user_skills` 下 Glob 找 `sloplint.mjs`（hallmark 目录下），对官网 HTML 跑 `--genre modern-minimal` 要求 0 FAIL。常见规则：`<style>` 首行保留 Hallmark 单行印章；颜色字面量只放 `:root`；不用纯 `#fff` 和 `#000`（按 lint 提示用接近色值并集中 `:root`）；不用破折号堆砌；大写缩写 JRE/LWJGL/GCL 适当包 `code` 标签（64 位小写 hex 不触发）；grid 用 `minmax(0,1fr)`；眉题不加字距（本计划不要眉题）。**原生 Kotlin View 不适用 HTML sloplint**，汇报时如实写「已做 ui-check 规则自查与像素级截图目检」。

---

## 10. 绝对红线汇总（违反即停工）

- 未经 S 过 Gate A、Gate B、Gate C 三次确认，不得跨过对应闸口；**无 S 明确发版令绝不打 tag `gv1.0.3`、绝不发正式 Release、绝不推 `gh-pages`**。
- 绝不伪造、预写或拿旧包顶替走查与长测数据；绝不放宽「防休眠单轮间隔」指标凑满 300 分钟。
- 绝不移动或重发桌面 `v1.8.3` tag；绝不改 `versionName`/`versionCode`；绝不碰官网 `patches/`、`buildings/`。
- 绝不把收款码图片、第三方捐赠 SDK、赞助名单或弹窗募捐塞进「为爱发电」；绝不把未核验的假链接写进 `gcl_afdian_url`；协助开通爱发电时不碰 S 的密码、验证码、实名与收款账户信息。
- 绝不盗用 SF Symbols、Mojang、网易原素材；图标保持黑白绿不动；界面内薄荷绿只留开关开启态。
- 绝不 `git add -A` / `git add .`；绝不泄露 GitHub token；绝不动他人定时任务、node_modules（`f-bloat`）或 `_bridge`。