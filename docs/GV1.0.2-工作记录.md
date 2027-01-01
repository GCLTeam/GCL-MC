# GCL GV1.0.2 工作记录（2026-12-31）

## 已完成（已推送、已发布）
- 提交链：7e38792（5 Tab + 下载页 + 我的页社区与站点 + 首页大图自定义 + 倾斜动效）→ ef83197（修 GclTheme.purple() 引用）→ 526fda2（版本 100002 / GV1.0.2 + 发布说明）→ tag `gv1.0.2`。
- CI：run 52989561635（ef83197，workflow_dispatch）success；tag 流水线 52990705340 发布 Release `gv1.0.2`（published 2026-12-31T15:37:31Z）。
  - 资产：`GCL-GV1.0.2-arm64-v8a.apk` 82,313,358 B；`SHA256SUMS.txt`；`GCL-website-gv1.0.2.zip`。
- 官网 gh-pages：提交 bcd0217（index.html 18,033 B 重做为黑底发布会风；下载指向 gv1.0.2；旧版 1.8.1 折叠区）。
- 口径：docs/GV1.0.2-口径.md 第八节（12 问复问裁定）。

## 未完成（2026-12-31 当天如实列出；逐项处置见文末「收尾轮」）
1. 模拟器实测：GV1.0.1 与 GV1.0.2 新包均未送进 L122222 模拟器点测（L122222 直连 github / ghproxy 不通，APK 未送达）；GV1.0.2 属「CI 编译通过即发版」，未真机点过。
2. 外观页 3D 预览卡片与 6 动作按钮（站立/走路/跑/潜行/坐下/挥手）：未做（3D 绘制页原有 3D 视图与动作保留）。
3. 3D 画板 / 画笔 / 调色盘重写：未做。
4. 旧 FCL 下载页删干净（`UIManager.getDownloadUI()` 旧进度弹窗替换）：未做。
5. 竖屏模拟器配置（截图用）：未做；官网仍用旧截图。
6. 官方 B 站链接：未取到 GCL-Team 的 UID（B 站接口被 412 拦截），暂跳 `m.bilibili.com/search?keyword=GCL-Team`。
7. 倾斜动效 / 首页大图换图 / 5 Tab 均未真机验证。
8. GRAPHITE 未完成清单与两个脚本回填：未做（在另一台机）。
9. 5 Tab 中的第 5 个定为「联机」（口径只写 4→5，未指定第 5 个名字），待用户确认。

## 概念稿 v2（2026-12-31 晚，待用户过目）
- 第一版概念稿被否（emoji 图标、通用手机框、观感廉价）。重做为 `concept-v2` 工程：图标取仓库 26 个 `ic_gcl_*.xml` 矢量图转内联 SVG，图片取 `drawable-nodpi` 原图（压缩到 900px 宽），单文件 HTML 约 2.0 MB。
- 内容：三栏展台（导航 / 440×943 真机框 / 改动清单与色卡）＋六屏（游戏、版本、下载、联机、我的、外观与贴图）＋玻璃模糊/不透明度滑杆 ＋ 鼠标倾斜动效 ＋ 外观页 Canvas 实时 3D 角色（拖动旋转、滚轮缩放、六动作）＋ 下载选版本/选实例 sheet ＋ 启动进度面板 ＋ 首页换大图 ＋ 手机视口适配。
- 自测：Playwright 1440×900 与 390×844 走全流程 17 张截图，pageerror / console error 均为 0。
- 本机设计技能（frontend-design / hallmark / ui-check / unslop）已用于收口；插件商店两次检索无候补技能。

## 收尾轮（2027-01-01，GV1.0.2 终版）

### 提交链（526fda2 之后，均已推 main）
- `eaa2f45` ci：发布工作流支持 workflow_dispatch 指定架构（x86_64 供模拟器实测，tag 仍默认 arm64）。
- `95653f1` feat：外观页 3D 预览卡 + 六动作（含坐姿动画 SitAnimation）、3D 绘画页 iOS 式工具栏（分段工具 / 粗细滑杆 / 大色板 / 白胶囊保存）、旧 FCL 下载页入口清零（整合包统一 GCL 进度框）、官方 B 站直链。
- `94efc04` fix：SkinRenderer 空皮肤 NPE 崩溃、GclDialog 圆角露白角、玻璃叠层撑高启动面板、联机页切模式内容与顶栏叠字、迷你标题栏 / 推入页顶栏覆盖状态栏。
- `5eb234b` fix：用户协议页改 GCL 深色风（EulaFragment.java → EulaFragment.kt）、启动页两处旧白底弹窗换 GclDialog、坐姿取景随模型下移不裁腿、3D 绘画页正视键白字与顶栏避状态栏。
- `0eaee8a` fix：3D 绘画涂不上色——glReadPixels 需 native-order 直接缓冲（旧堆缓冲每帧抛异常被渲染循环吞掉，拾取恒 -1）；无命中退回同帧快照 CPU 射线拾取。
- `148f068` fix：联机页顶部占位去重（初始双倍留白）、关于页隐藏与顶栏重复的「关于」小标题、平台列改构建号、关于页亮点文案更新到 GV1.0.2。
- `982e5d4` / `9500db6` debug：临时诊断日志（GCLPICK），取证后已全部移除，保留在历史中。
- `8d0e871` fix：3D 绘画涂不上色根因之三——overlayEnabled=false 时第二层面片仍被绘制，空白模板整张不透明灰导致第二层完整盖住第一层；SkinRenderer.drawPart 在 overlay 关闭时跳过第二层，GclPaintActivity 新增 fillSkinBaseTemplate 只按 MC 盒式 UV 铺第一层六部件，第二层 UV 留透明。

### 取证过程（L122222 emulator-5554，x86_64 CI 包）
- 日志确认 FBO 拾取有效（u=0.369,v=0.420 → target=0,tx=23,ty=26）、applyAt 写入成功（ffb22222）、渲染线程上传贴图成功（oldId=2→260），但屏幕胸口无红 → 判定为第二层遮挡第一层。
- FCLPath.FILES_DIR 为应用私有目录，设备未 root 且 run-as 不可用，无法 pull 保存的 PNG，只能走日志与截图取证。

### 模拟器全流程实测（8d0e871，pm clear 后走首启）
1. 新深色用户协议页（绿色 GCL 图标／胶囊分段／深色正文卡／白色胶囊「同意并继续」）正常。
2. GclDialog 深色「存储权限说明」圆角正常；未授权提示弹窗同为深色。
3. 运行环境页各内置组件显示「未安装」→ 滑到底点「安装 / 修复运行环境」约 60s 进主界面。
4. 首页「开启悬浮球？」弹窗 → 关闭 → 我的 → 外观与贴图：默认皮肤 3D 预览卡、六动作按钮、分类胶囊、3D 绘制 / 导入图片 / 生成资源包均在。
5. 3D 绘画：浅灰底图（只铺第一层）+ 红板选色 → 点胸口出现红点 → 拖画出一整笔红色 → 撤销 / 重做（本轮内可用；重进页面撤销栈为空，提示「没有可撤销的步骤」属设计如此）→ 保存 toast「已保存并设为当前：skin_xxxx.png（64×64）」→ 返回外观页模型可见红色。
6. 重进 3D 绘画：已存皮肤（带红色笔画）回读正常；再画蓝点 → 撤销移除 → 重做恢复；系统返回键直接回外观页，未保存的蓝点不落盘（已存红色笔画保留）。
7. 外观页点「坐下」坐姿正常不裁腿，再点「站立」复位。
8. 联机页：顶部留白正常、无叠字；陶瓦联机 / EasyTier 直连切换后设置区正确变化。
9. 下载页：搜索框、热门推荐（拉取中）、四分类卡、导入整合包行正常，无旧 FCL 残留。
10. 关于页：无重复「关于」小标题，版本 GV1.0.2 (100002)、构建 100002、GPL-3.0、更新内容四条、项目信息与致谢齐全。

### 遗留（转入后续）
- 旧 FCL `ui/download` 整包 31 文件未删（仅切断 GCL 入口；牵连 UIManager / manage / Versions，留待后续）。
- GV1.0.3 首项：「版本选择」跳官网改为直接下载；GV1.0.3 全范围测试 GV1.0.2 至少 5 小时。
- 官网手机竖屏截图未补（capability B5），官网暂用桌面截图。
- 底栏第 5 标签名「联机」待用户确认。

## 终版发版记录（2027-01-01 02:37 CST）
- 终版提交：`bd6f81a`（main：c48ad76 发布说明/工作记录回写 → bd6f81a 仓库 website 目录同步为 gh-pages 现行官网 + 实测截图 shots/*.jpg）。
- tag `gv1.0.2` 强制重指 `bd6f81a`（标签对象 3d88d00），CI run 53017255510 success（arm64 发布构建；此前 c48ad76 的 run 53016992799 已取消避免并发写 Release）。
- Release `gv1.0.2`（id 505534927）资产已更新：
  - `GCL-GV1.0.2-arm64-v8a.apk` 82,321,262 B，SHA-256 `a38e7bdb6f59880ad4358908646b0d2c1d976085947b237f74d31527caf6d3f2`；
  - `SHA256SUMS.txt` 92 B（同上）；
  - `GCL-website-gv1.0.2.zip` 329,446 B（26 文件，含 shots 5 张新截图）；
  - 发布说明正文 = docs/releases/gv1.0.2.md（发布日期 2027-01-01，已删「已知未完成」）。
- 官网 gh-pages：提交 `00adbee`（五张截图换本机模拟器实测新图，改为仓库内相对路径 shots/*.jpg），线上 gclteam.github.io/GCL-MC/ 200，shots/home.jpg、shots/look.jpg 200。
- 模拟器验证包：8d0e871 与终版 bd6f81a 代码差异仅文档与 website 目录，运行时代码一致（终版含 8d0e871 全部修复）。

## 官网改版记录（2027-01-01 04:22 CST）
- 起因：用户判官网「跟那个 AI 做的一样」（AI 味、廉价感）。诊断：黑底绿径向光晕、`#3ddc97` 绿强调、每段对仗口号式标题、滚动渐显与统计条、竖屏假手机框内装 16:9 横屏图。
- 用户选择（选择题两题）：① 推倒重做，改「苹果官网式产品页」；② 截图由我方重截手机竖屏再放进真机框。
- 截图重截：模拟器 `wm size 900x1600` + 重启得 900×1600 竖屏（LD 锁横屏，`user_rotation` 无效）；默认 Alex 皮肤；截取 8 张（游戏首页 / 我的 / 外观与贴图 / 3D 绘画 / 下载 / 多人游戏 / 关于 / 版本），转 660 宽 JPG。
- 选图取舍：下载页（模拟器无外网，热门榜拉取中、下方大片空白）与多人游戏页（内容仅占顶部 1/4）不放进产品页，正文以文字说明；`联机` 段改为纯文字两栏。官网实际用图 6 张：home / look / paint / versions / me / about。
- 新版页面（gh-pages 提交 `0bcebf1`）：白底 Apple 风；固定半透明毛玻璃顶栏（GCL 标 + 外观/版本/联机/规格/更新日志 + 下载 GV1.0.2）；Hero 巨字 GCL + 副标 + 蓝色文字链接 CTA + 真机框装竖屏首页；分节 外观与贴图（两机：外观 + 3D 绘画）/ 版本与下载（版本页单机 + 选版本/找模组两栏）/ 联机（文字两栏）/ 我的（我的 + 关于两机）/ 技术规格（dl 行，含 SHA-256 全值）/ 下载（黑色胶囊按钮 + ghproxy.net、gh-proxy.com 镜像 + SHA256SUMS.txt + Releases）/ GV1.0.2 更新内容（6 条）/ 极简页脚。无滚动渐显、无统计条、无绿色光晕。
- 渲染校验：vm 上 Playwright + `/usr/local/bin/chromium` 1440 宽与 390 宽全页截图逐段核对，修正两处（外观段两机并排+文字下置两栏；去掉图片懒加载导致整页截图空白）。
- 同步：gh-pages `0bcebf1` 已推送；仓库 `website/index.html` 与 `website/shots/`（6 张）同步同内容，提交 main `c1219cb`（含本记录）。
- Release `gv1.0.2` 网站资产更新（2027-01-01 04:24 CST，直接替换资产、不重跑 CI）：旧 `GCL-website-gv1.0.2.zip`（979619214）已删，新资产 id 980055126，463,679 B，SHA-256 `d6847c36f89b7e372916e1a66cc9ac5c138707598cc88c54adca231f142c01fa`（含新版 index.html 与 6 张竖屏截图）；APK 与 SHA256SUMS.txt 未动；Release updated_at 2026-12-31T20:24:33Z（=04:24 CST）。
- 线上复核：gclteam.github.io/GCL-MC/ 200、标题与正文为新版，7 张图（icon + 6 截图）naturalWidth 660×1173 全部加载成功，shots/*.jpg 与 site.webmanifest 200。

## 官网图标修正（2027-01-01 04:30 CST）
- 用户指正：官网图标还是旧的蓝底白 G（FCL 时代残留）。处理：删掉旧蓝图标，全站只留应用本体「黑白绿」图标（白底圆角 + 黑色 G + 绿色方块，取 `FCL/src/main/res/drawable-nodpi/gcl_icon.png` 1024×1024 为唯一母版），重生成 apple-touch-icon(180) / icon-192 / icon-512 / favicon-32 / favicon-16 / favicon.ico；顶栏图标 20px 加 1px 细描边使白底图标在白色导航上可见。manifest：start_url 由 `/GCL/` 修正为 `/GCL-MC/`、scope、背景与主题色改 `#ffffff`。
- 提交：gh-pages `22ff411`；main `6078fda`（同步 website/ 图标与 manifest）；Release 网站 zip 再次替换（旧 980055126 已删，新 id 980079657，452,891 B，SHA-256 `c1fe5bb45e061cf17ddcbfe6c4cb0f5a23510a6f525d3cd7be5c42464b71092f`）。
- 待办（同轮提出）：① 3D 绘画页皮肤模型表面没有像素网格（现仅背景有 GridOverlayView 细格，模型无格线）；② 官网 UI 仍被判「一眼 AI 味」，待定方向后重做。

## 3D 绘画像素网格（待发小补丁，2027-01-01 04:50 CST）
- 用户指正：3D 绘画「人物上也没有网格」。根因：皮肤/披风走 SkinRenderer 的 GL 路径，只有背景叠了一层 GridOverlayView 细格，模型表面没有像素格。
- 修复：`SkinRenderer.kt` 片元着色器加 `uGridOn` / `uGridSize`，按贴图像素把 uv 换算成格，靠格边界压暗成线；`GclPaintActivity.kt` 只在 3D 绘画（皮肤 / 披风）开启 `gridEnabled = true`、`gridW/gridH = 位图宽高`，外观页 3D 预览不显示。
- 实测：CI workflow_dispatch（x86_64，run 53034003875）出测试包（83,414,681 B，sha 3e438676…c64ff）装 L122222 模拟器（900×1600 竖屏）；空白模板上头部 8×8、躯干与四肢逐格可见；点涂与拖画正常，红色笔迹落在所点像素，撤销重做未受影响。
- 版本号处置：先误把版本号升到 GV1.0.3/100003 出包，用户纠正——不发新小版本，小补丁版本号用「GV1.0.21」式（在 GV1.0.2 后追数字）。已在分支撤回版本号（提交 ba1362c，回到 GV1.0.2/100002），网格修复并入 main 待发；分支 gv1.0.3 删除；未打 tag、未发 Release。
- 待办：小补丁正式发布时，versionName 用 GV1.0.21（versionCode 拟 100021，发布前再确认），并同步官网版本与截图。

## 官网 v3 改版（2027-01-01 04:51 CST）
- 缘由：用户评官网 v2（苹果风白底）「一眼 AI 味」，四问全中（模板结构、小标题腔、截图拼贴、文字无硬信息），方向定为「照一个具体站点做，由助手挑参照站点」。
- 参照：linear.app。版式语汇照搬：近黑中性底（#08090a）、1px 细分割线、三级文字灰阶、唯一强调色（应用图标绿 #30d158，仅用于图标里）、白底黑字胶囊按钮、等宽字体写版本与校验值；不用渐变光晕、无大标题口号、无居中英雄区。
- 结构：56px 毛玻璃顶栏（图标+GCL、五个锚点、GV1.0.2 版本号、下载）；首屏左右分栏（标题+一句说明+两个按钮+等宽元信息 / 手机外框实机图）；界面区横向滚动 6 张 GV1.0.2 竖屏截图（900×1600 模拟器实机）带事实图注；功能区两列定义表 9 行（版本/下载/整合包导入/外观与贴图/3D 绘画/联机/运行环境/键位与存档/来源与许可），全部为代码或截图可核的数字（12 个正式版 26.4.1–1.21.7、40 步撤销、16 色、64×64、JRE 8/17/25 + LWJGL 3.3.3、7 种加载器 6 种渲染器、FCL 1.3.5.3）；下载区深色面板逐行列出 版本 GV1.0.2（100002）/ 文件 GCL-GV1.0.2-arm64-v8a.apk / 78.5 MiB（82,321,262 字节）/ SHA-256 a38e7bdb…d3f2 / Android 9+ arm64-v8a / GPL-3.0，附 SHA256SUMS、Releases 与两个镜像；更新日志只留 GV1.0.2。
- 口径：网格修复与 GV1.0.3 均未发布，全站不提，版本、截图、功能均按 GV1.0.2 已发布事实。
- 提交：gh-pages f07e1cb；repo website 同步 02fd541；Release gv1.0.2 的 GCL-website-gv1.0.2.zip 资产换新（旧 980079657 删，新 980162051，453,193 B，sha256 b6274697845614235a2cd14a8f5245c8035d5afc32eb7f458b7dfd2812781a6f）。
- 核对：Playwright 1440 宽全页高 3778px、390 宽 5314px；线上首页只含 GV1.0.2 字样；ghproxy.net 镜像 206 可下。
- 另（2027-01-01 05:10 CST 查清并修正）：两处 patch.json 不一致，gh-pages 上的（issued_at 2026-12-26T16:52:31+08:00）用公钥 gcl-patch-ed25519.pub 验签通过；repo/website 里的（issued_at 2026-12-20T09:14:11+08:00）验签失败——是 gh-pages 提交 efc3f71「重签补丁清单」只改了一个分支。已把通过验签的那份同步进 repo/website 并提交。


## GV1.0.21 小补丁（2027-01-01 05:55 CST）
- 版本：`FCL/build.gradle.kts` versionName GV1.0.21、versionCode 100021（versionCode 数字为本轮自定，待用户追认）；`gcl_about_whats_new` 与 `gcl_about_new_1..4` 中英文改为 GV1.0.21 四条；新增 `docs/releases/gv1.0.21.md`；`GCL-CHANGELOG.md` 置顶 GV1.0.21 段。提交 `ca97acd` 推 main。
- 代码：3D 绘画像素网格（SkinRenderer `uGridOn`/`uGridSize`）；删除旧 FCL `ui/download` 31 文件 + 3 个 androidTest；移出 `util/ModpackTaskFactory.java`、`util/InstallFailureDialog.java`；UIManager 10→9 页位（main0 manage1 controller2 multiplayer3 setting4 account5 version6 sites7 me8）；MainActivity pageSelectedListener 6/7/8 映射；manage 各页跳转改 `MainActivity.openDownloadPanel()`；Versions.importModpack → `pickModpackFile()`，installDownloadedModpack → `installDownloadedModpackFile`，updateVersion 改下线提示。
- CI：workflow_dispatch x86_64（run 53037490843）success，单测与 release 构建全绿；产物 `GCL-MAIN-x86_64.apk` 83,326,241 B，sha256 5c70220e18528e9f90a3b0366e04ef547a8a6ec7c80b44f0bce253769aa7085e。
- 模拟器实测（L122222，x86_64 Android 9，wm 900×1600 / density 320，模拟器无外网）：全新安装后走完协议→存储权限→内置运行环境安装，进主界面；底栏 游戏/版本/下载/联机/我的 五标签逐一切换正常，下载标签为 GCL 自有下载页；我的页显示 GV1.0.21 (100021)；关于页显示 GV1.0.21 (100021)、已是最新发行版、更新内容四条；外观与贴图 3D 预览默认皮肤无格线；3D 绘制空白模板 64×64 格线可见，白色画笔拖画笔迹可见、格线保留，保存生成 skin_2165281（352 B）并回外观页显示新皮肤，随后删除恢复默认皮肤。未复测：manage 各页跳转下载（需已装版本/模组数据触发）、arm64 真机。
- 清理：实测后 `adb uninstall com.gcl.launcher`、`wm size reset`、`wm density reset`（还原 1600×900 / 240）。测试包留 `E:\GCL-test\gv1021\`。

## GV1.0.21 发布与官网同步（2027-01-01 06:35 CST）
- 打标签 `gv1.0.21`（annotated，指向 `4580ada`）推 origin，CI run `53040703220` success（单测 + arm64 release 构建 + 发布 Release）。
- Release `gv1.0.21`（id 505853715，published_at 2026-12-31T21:31:30Z = CST 2027-01-01 05:31）资产：
  - `GCL-GV1.0.21-arm64-v8a.apk` 82,233,514 B（78.4 MiB），SHA-256 `8fd46fb8d7a4ddc839a20d87ef7588d7cf7699ca51366017bbac6ff8db6c6546`；
  - `SHA256SUMS.txt` 93 B（同上，已 curl 核对）；
  - `GCL-website-gv1.0.21.zip`（首次 453,068 B，CI 自动打包旧站；官网更新后替换为 id 980326359，577,956 B，sha256 `b9786c426095d9a04ebc7d0c1ba60b79e4857ea9304139adc486b5e2f621da9d`，27 文件含 GV1.0.21 截图）。
  - Release 正文 = `docs/releases/gv1.0.21.md`（含模拟器实测段）。
- 官网（gh-pages 提交 `d3d1488`）：版本/下载/元信息全改 GV1.0.21/100021、APK 名 `GCL-GV1.0.21-arm64-v8a.apk`、78.4 MiB（82,233,514 字节）、SHA-256 8fd46fb8…c6546、三段下载链接与镜像改 gv1.0.21；关于截图副标改 GV1.0.21；3D 绘画功能行加像素网格（皮肤 64×64、披风 64×32，预览无网格）；更新日志新增 GV1.0.21 条（当前版本），GV1.0.2 条标「上一版本」。
- 截图：L122222 模拟器 x86_64 测试包（`GCL-MAIN-x86_64.apk`）重装，wm 900×1600 / density 320，首次流程后截六张 900×1600（游戏首页有网加载出 26.4.1-rc-4、外观与贴图、3D 绘画空白网格、版本、我的、关于 GV1.0.21），缩为 660×1173 JPG 写 `site_gv102/shots/` 与 `repo/website/shots/`；截后卸载、还原 1600×900 / 240。
- 渲染校验：Playwright 本地 file:// 1440 宽全页 4077px、390 宽 5810px，切片核对首屏/界面带/功能表/下载面板/更新日志；线上 https://gclteam.github.io/GCL-MC/ 200，含 GV1.0.21 12 处、无 gv1.0.2 下载链接、shots/paint.jpg 80,593 B 为新图、SHA 为新值；ghproxy.net 镜像 200。
- 仓库同步：`website/`（index.html + 6 张 shots）提交 main `93d3d42`。

## GV1.0.21 改号重发（100020）与三旧页清零

- 2027-01-01 用户选择题答复：versionCode 改 100020 并另出补丁包重发；底栏第 5 标签保持「联机」；本轮代码项全做（清旧 FCL 三旧页、CreateAccountDialog 旧弹窗处理、GclKeysPage 拖拽编辑核实、英文 76 条拼接串）；本轮测试先跑 GV1.0.1 十步与 manage 跳转下载复测，5 小时全范围测试不选。
- 代码（提交 `e22aad0`）：`FCL/build.gradle.kts` versionCode 100021 → 100020；删除 `ui/account`（10 文件）、`ui/controller`（12 文件）与 `ui/setting` 下 SettingUI / LauncherSettingPage / LauncherSettingAdapter / PluginManagePage（26 个源文件共约 8600 行，另删仅被其使用的 28 个布局）；保留 AboutPage / VersionSettingPage / SettingGroup；`UIManager` 页位 9 → 6（首页 / 版本管理 / 联机 / 版本 / 下载 / 我的），去掉 controllerUI / settingUI / accountUI；`MainActivity` openAccount / openSettings / openAbout / openController 与 pageSelectedListener 映射、`VersionSettingPage` 控制器入口、`Versions.ensureSelectedAccount` 改走 GclRouter；`GclLoginDialog` 去掉旧 accountUI 回调；MainActivityTest 同步断言。
- 旧 CreateAccountDialog（只被旧 AccountUI 与服务器列表调用）随旧账号页删除，登录弹窗仅剩深色 `GclLoginDialog`，离线账户在账号页内联创建。
- 英文拼接串：新增 `assets/gclui_i18n_en_patterns.tsv`（80 条 {0}/{1} 模板）与 `GclI18nPatterns`，`GclText` 精确未命中时走模板匹配回填变量；新增 `GclTextPatternTest`。
- GclKeysPage 拖拽编辑核实：`GclKeyEditorView` + `GclKeyGeometry` 已于 `c764da1`（GV1.0.1 第六批）内置，无需再改代码。
- 重发：删除旧 Release 505853715 与旧 tag，force 重指 `gv1.0.21` → `e22aad0`，CI run 53043327353 success；新 Release id 505871628：APK 82,113,329 B（78.3 MiB）、SHA-256 `c0028b9f5bc5533aa1b816d7892bc06ce02c34378c03d2bc9a35240b7efa40d0`；官网 zip 重打为 578,328 B 并替换；gh-pages 与 website/ 已同步 100020。


## GV1.0.21 键位编辑器三轮修复与最终重发（2027-01-01）

- 模拟器复测键位布局页发现缺陷并修复三轮（commit `5e7de02` → `776754b` → `4d9c099`，均推 main；每次删除旧 Release、强推 tag `gv1.0.21` 触发 arm64 Release，另 `gh workflow run gcl-release.yml --ref main -f arch=x86_64` 出 x86_64 测试包重装复测）：
  1. `5e7de02`：按键子视图改构造期建立、`onLayout` 直接 layout、子树 `measure`。按键出现，但文字被裁、绿手柄不可见。
  2. `776754b`：`onMeasure` 显式测量背景 `ImageView`（原重写 `onMeasure` 未调 `super` 致背景 0×0）；`fitLabel` 单行自适配字号（12sp 上限、≥6sp、放不下 `ellipsize END`），label 去 `includeFontPadding`。背景显示、文字不换行；但「Input / BackSp」被 22dp 手柄压字。
  3. `4d9c099`：手柄 22dp → 16dp、圆角 8dp、负边距 −4dp；label padding 右 8dp、下 6dp；`fitLabel` 可用宽 = 按键宽 − 12dp。模拟器截图 `28_keys_f.png` 验收：背景底图显示、按键文字单行（「In…」「Bac…」按宽度省略，Enter / Q / E / 方向 / 符号键清晰）、手柄不压字。
- 交互实测（在 `ae5a47e5` 包上）：拖动「方向」大框（180,790 → 320,740）位置更新并选中高亮（`24_drag_after.png`）；拖右下角手柄（338,520 → 470,640）放大（`25_resize.png`）；返回再进页位置与大小保留（`26_reenter.png`），并在其后两次 `adb install -r` 覆盖升级后仍保留（布局文件落盘）。
- 首轮设备走查（更早的改号重发包已过）：首启协议 → 存储权限 → 运行环境安装 → 悬浮球 → 首页 → 五标签（游戏 / 版本 / 下载 / 联机 / 我的）→ 账号页 → 外观与贴图页 → 设置 → 关于页；英文页脚 `GV1.0.21 (100020)`；logcat 无 FATAL。
- `manage` 跳转下载复测：计划用 `am start --ez open_download_panel true` 投递，实际被系统拒绝（`Permission Denial: ... MainActivity not exported from uid 10056`），应用正常重启后首页、五标签、下载页均正常（`30_relaunch.png`）。未覆盖：`manage` 各页跳转下载（需已装版本/模组数据从 UI 触发）。
- 最终 Release `gv1.0.21`（id 505919321，published_at 2026-12-31T23:06:56Z）资产：`GCL-GV1.0.21-arm64-v8a.apk` 82,113,837 B（78.3 MiB）SHA-256 `b9b73712aa938b301cc7eda54aa55fd54d12468c3b6ea8ad3d8b6a38f7e6fb6d`；`GCL-website-gv1.0.21.zip` 578,328 B；`SHA256SUMS.txt` 93 B（sha256 `5e5c185dbe26eee60abb4c8ff3ea93aea27a495b4073dfda966801e9f9975768`）。x86_64 测试包 `/tmp/art21g/GCL-MAIN-x86_64.apk` 83,206,568 B sha256 `dd6e29054243b6cc9bdd511c77f9aabd9c3017c42335a8d06d859c6ebecd7b1f`，镜像 `https://aka.doubaocdn.com/s/l4l6tBSKPI`。
- 官网（gh-pages 与 `website/`）：下载面板大小改 82,113,837 字节、SHA-256 改 b9b73712…fb6d；更新日志 GV1.0.21 条补键位拖拽与三项修复；功能表「键位与存档」补可拖拽改位置与大小。官网 zip 从 `repo/website/` 重打（不含 `.git`，578,251 B，sha256 `9fe459a1a8f9d16b3abc2a2529f93aefa9420c555f42c378accbfcf83cfbba6f`），替换 Release 资产（新 id 980752070）；Release 正文同步为 `docs/releases/gv1.0.21.md` 最新内容；gh-pages 提交 `fa38ab0`、main 提交 `104332a`。

## GV1.0.21 下载入口界面级复测（2027-01-01 07:40 CST）

- 为触发「已装版本」界面路径，在模拟器 `/sdcard/FCL/.minecraft/versions/26.4.1/` 放入最小版本清单 `26.4.1.json`（id 26.4.1、release）与空 `26.4.1.jar`，重启后「版本」页 26.4.1 显示「已安装」，点进版本详情页（启动游戏 / 版本设置 / 模组管理 / 资源包 / 光影 / 存档 均正常，`34_ver.png`）；再放入一个最小 `TestPack.zip` 资源包，资源包页列 1 项正常（`38_rp.png`）。复测后已删除构造数据。
- 实际入口复测：首页右下悬浮圆形搜索钮 → 底栏「下载」高亮并进入 GCL 下载页（模组/整合包/资源包/光影四卡与导入整合包均在，`37_searchbtn.png`），通过。
- 旧 `manage` 各页跳转调用点（`ModListPage.java`、`LocalModListAdapter.kt`、`ResourcePackListPage.kt`、`ShaderPackListPage.kt`）对应的旧 FCL 页面在 GV1.0.21 的界面里已不可达：版本详情页进的是 GCL 模组页（空态，无跳转按钮）与 GCL 资源包页（无下载按钮）；`MainActivity` 的 `open_download_panel` extra 需从通知栏 PendingIntent 触发（下载任务结束点通知），模拟器无外网下载任务，未触发。记录为「入口可测部分已通过，旧 manage 页面路径已随旧界面下线不可达」。

## Windows 桌面端 1.8.1 MSI 实机验证（2027-01-01 07:50 CST，DESKTOP-5J65LC8）

- 下载：直连 GitHub 发布域名超时，改走 ghproxy.net 镜像取 `GCL-Desktop-1.8.1-x64.msi`（92,053,504 B，54s），SHA-256 `82a0395c1d65df06727b5ed02c1752a17637ba66724df8d32f33b062a83b82d7` 与 `SHA256SUMS-desktop.txt` 一致；文件留在 `E:\GCL-test\win-msi\`。
- 管理员解包（`msiexec /a ... /qn TARGETDIR=...`，不写注册表不装系统）：目标目录在 E 盘两次失败（Error 1310 写 `d3dcompiler_47.dll` 失败，换目录同样，属本机 E 盘环境限制，不是包问题）；改到 C 盘临时目录后 exit=0，解出 73 个文件，主程序 `gcl-desktop\GCL Desktop.exe` 188,768,256 B，FileVersion 1.8.1、ProductName「GCL Desktop」。
- 实机启动：`GCL Desktop.exe` 启动后 4 个进程（Electron 主进程 + 渲染/GPU/工具进程）Responding=True，主窗口标题「GCL」；验证后全部结束进程并删除临时解包目录。
- 仍未做：macOS DMG（本环境无 macOS，且 DMG 未签名）。

## 2027-01-01 更新弹窗修复 / 建筑列表内置页 / 官网标题区分同名项目（源码已提交，待编译发版）

- 更新检查（`GclV16.kt`，commit 63c2c55）：
  - 版本号解析改为先去掉首个数字前的全部非数字字符再逐段比较，`GV1.0.21` 与 tag `gv1.0.21` 均解析为 1.0.21，修复旧版更新后仍被判定“有新版本”的问题。
  - `checkUpdate` 读取 Release `assets`，按 `Build.SUPPORTED_ABIS` 选 APK；弹窗改为「立即更新」→ `downloadAndInstall` 应用内下载并调系统安装器（`FileProvider`），镜像回退 `ghproxy.net` / `gh-proxy.com`，不再跳 GitHub 网页。
- 建筑列表内置页（commit 9c4d525）：新增 `GclBuildListPage.kt`，「我的」页新增入口行；管理 `FCL/gcl/buildings` 下的 .schem/.schematic/.litematic/.nbt/.mcstructure/.zip，支持导入、查看、删除；在线建筑库入口预留（库地址未配置时说明）。
- 官网（gh-pages 5a274c8）：`<title>` 与描述补「GCLTeam 官方」「Graphite Craft Launcher」「Android」区分同名项目。
- 未做：云主机无 Android SDK，未编译、未在模拟器验证、未打新版本包；在线建筑库/模组配套结构包未接服务端。
- 五小时巡检（L122222）：10:15 已 63 轮，0 崩溃/0 ANR，计划 13:17 结束。

## 2027-01-01 电脑版 1.8.2（建筑列表内置页）
- 电脑版（Electron）版本 1.8.1 → 1.8.2：`desktop/package.json`、`package-lock.json`、`engine.js` launcher_version、`net.js` UA、界面关于页/标题栏、测试断言同步。
- 新增建筑列表：主进程 `buildings.dir / list / import / delete`（目录为配置目录下 `buildings`，支持 .schem/.schematic/.litematic/.nbt/.mcstructure/.zip，一级子目录作为分类）；「我的」页新增「建筑列表」卡片，可导入、刷新、删除。
- 工作流 `gcl-release.yml` 触发标签收窄为 `gv*`，桌面端 `v*` 标签不再误触发 Android 构建。
- 电脑版测试 32 通过 / 0 失败（另有 1 跳过）。

## GV1.0.23 在线建筑库接入、重打包与 GitHub 文案更新（2027-01-01，云主机）

- 首发构建（10:47–10:54 CST，run 53077984634，commit bd8a49a，Release 506067054）产物 `GCL-GV1.0.23-arm64-v8a.apk` 82,130,813 B / SHA-256 a327193802d8cdae253c31b71f9a998c3fb210e7baf08e5296610a1c15b336b2。**复核发现下载地址缺陷，首发包作废（Release 已删除）**：
  1. `index.json` 的 `file` 字段相对 `buildings/files/`，首发代码拼在 `buildings/` 后 → 29 条直连全部 404（实测 `buildings/mechanical/piston_door2x2.schem` = 404，`buildings/files/...` = 200）；
  2. OpenBagTwo 4 条 `.litematic` 文件名含空格，未编码 → Java `HttpURLConnection` 实测回 **400**；
  3. `ghproxy.net` / `gh-proxy.com` 只代理 github.com 与 raw.githubusercontent.com，对 `*.github.io` 分别回 **403** / **404**，首发镜像回退对结构库无效；索引本身无镜像。
- 修复（amend 为 `403336d`，强推 main 与 tag `gv1.0.23`；CI run 53079995608 success）：
  - 新增 `GclBuildingLib.kt`（纯 JVM）：`files/` 前缀、逐段百分号编码（空格 → `%20`）、候选地址 `Pages 直连 → raw.githubusercontent.com/gh-pages → ghproxy.net(raw) → gh-proxy.com(raw) → jsDelivr`、索引同样走 5 个地址、分类目录名清洗；
  - `GclBuildListPage.kt`：索引按候选地址逐个尝试（空列表也算失败）、失败页新增「重新加载」、下载按候选地址逐个尝试、落地到 `建筑库/<分类>/`（如 `机械与活塞/piston_door2x2.schem`，与结构包 zip 目录一致）、同条目下载中重复点按去重（`inFlight`）、下载后 toast 带分类路径；`GclMeUI.kt`「建筑列表」副标题改为「可从在线建筑库下载开源结构」；
  - 新增单测 `FCL/src/test/java/com/tungsten/fcl/gclui/GclBuildingLibTest.kt`（6 条：`files/` 前缀、空格编码、直连与 4 个镜像顺序且不含 `ghproxy.net/https://gclteam.github.io`、索引地址、逐段编码、分类目录名清洗）。
- 线上按 App 同规则逐条验证（云主机 Python 脚本）：直连 29/29 成功、字节数与 SHA-256 全部与 `index.json` 一致；`AChromoss v0.4.litematic`（含空格）与 `piston_door2x2.schem` 在 5 个地址（直连 + 4 镜像）均回 200；旧规则 404 复现。
- 重打包 Release：id **506077658**（published 2027-01-01T03:12:08Z = CST 11:12）；`GCL-GV1.0.23-arm64-v8a.apk` **82,131,785 B（78.33 MiB）**、SHA-256 **0b6152e2b1d115fac1090be67c9019ae019316b0f4d9eebd3de070d4f499d89f**（云主机重新下载实测与 `SHA256SUMS.txt` 一致，APK 内 dex 含 `GclBuildingLib` 与 `cdn.jsdelivr.net/gh/GCLTeam` 字符串）；`GCL-website-gv1.0.23.zip` 822,121 B（从更新后的 `website/` 重打，SHA-256 f9c3a18ccdb988d14c197572d63594a8cbc22db6d1f4f25c4fddf42024dd910b，替换资产 id 981587665）；Release 正文 = `docs/releases/gv1.0.23.md`。
- 官网（gh-pages **f15640d**，与 `b205fd7` 的 `website/` 同步）：下载卡 GV1.0.23 / 100023 / 82,131,785 字节 / 0b6152e2…d89f，链接与两个镜像改 `gv1.0.23`；功能表新增「建筑列表与在线建筑库」；下载面板新增 `buildings/index.json` 与 `buildings/GCL-OpenStructures-1.0.zip`（29 条，118,798 字节）入口；dl-note 写明「macOS DMG 未签名，首次打开需右键「打开」」；更新日志新增 GV1.0.23 条（当前版本），GV1.0.22 改标「历史版本」。线上 curl 复核：HTTP 200，与仓库 `website/index.html` 逐字节一致，GV1.0.23 11 处、无 `releases/download/gv1.0.22` 残留链接、APK / 结构包直链与两个镜像 206 可达（GitHub Pages 偶发 503，来自本机网络的边缘超时，重试即 200）。
- GitHub 文案（main **40f2da4 / 49c5064**）：`README.md`、`README_EN.md`、`README_RU.md` 当前版本段与版本表、下载表、功能列表、GitHub Actions 说明更新到 GV1.0.23（Android）与 1.8.2（桌面端），写明 `gv*` 触发安卓构建、`v*` 触发桌面端构建、`workflow_dispatch` 的 `arch` 参数只出构建产物；`GCL-CHANGELOG.md` 补 `[GV1.0.23]`、`[GV1.0.22]`、`[GV1.0.2]`、`[GV1.0.1]` 四段与官网章节；`NOTICE.md` 与 `website/NOTICE.md` 增补开源结构库来源与许可证（Schem-at/Nucleation MIT 25 条、OpenBagTwo/Schematics AGPL-3.0 4 条）；仓库简介改为「支持 Android、Windows 与 macOS」，新增 topics（minecraft、minecraft-launcher、android、windows、macos、electron、fabric、forge、neoforge、gplv3）。
- 测试包：x86_64 经 `workflow_dispatch`（run 53080015629 success，ref main @ 403336d）产出 artifact `gcl-release-x86_64`，解压 `GCL-MAIN-x86_64.apk` 83,224,512 B / SHA-256 36260267f6b407bdec2744b82a7fe396761a71f0ab61c7687ba8b49793f03504，已放 L122222 `E:\GCL-test\gv1023\`（同时放正式 arm64 包，两个哈希在 L122222 复核一致）；模拟器 `ro.dalvik.vm.native.bridge=libnb.so`、`abilist` 含 `arm64-v8a`，具 ARM 转译。
- 模拟器实测（等待五小时巡检 13:17 收官后执行）：结果见下节。
