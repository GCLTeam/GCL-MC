# GCL GV1.0.21

发布日期：2027-01-01

本版为 GV1.0.2 之后的首个小补丁（版本号按小补丁规则在 GV1.0.2 后追加数字，不另起 GV1.0.3）：
3D 绘画的皮肤与披风模型表面加像素网格；清理旧 FCL 下载页、账号页、控制器页、设置页四套旧界面；补齐含变量拼接串的英文词条。
构建号：**versionCode 100020**（首发包误记为 100021，本包按约定改为 100020 并整包重发，旧 100021 包作废）。

## 更新内容

### 外观与贴图 · 3D 绘画像素网格

- 皮肤与披风模型表面按 1 个贴图像素划格：片元着色器按 `uGridSize`（贴图宽高，皮肤 64×64、披风 64×32）把 uv 分格，在格边界压暗成深灰格线。
- 空白模板上即可看到逐像素格线；涂色后格线仍可见，能看清每一笔落在哪一格。
- 网格只在「3D 绘画」页开启；「外观与贴图」页的 3D 预览不带网格。
- 只画在模型表面，不改拾取缓冲：点涂、拖画、画笔 / 橡皮 / 吸管、粗细滑杆、撤销 / 重做（40 步）与保存 PNG 行为不变。

### 清理旧 FCL 下载页

- 删除旧 `ui/download` 整包 31 个文件（旧 DownloadUI 及其子页、旧版本安装页、旧整合包/模组/收藏页），约 6700 行。
- 旧主界面页位（位置 2）移除；旧入口改走 GCL 页面：模组列表「跳转下载」、资源包 / 光影页「下载」跳到 GCL 底栏「下载」页；旧版本页「导入整合包」改走 GCL 文件选择与进度框安装；旧整合包更新入口改为明确提示。
- 移出仍在使用的两个纯逻辑类：`util/ModpackTaskFactory`（整合包安装任务构造）与 `util/InstallFailureDialog`（安装失败报错弹窗）。
- 旧下载页的 3 个 androidTest 与 MainActivityTest 里对 `downloadUI` 的断言一并删除。

### 清理旧 FCL 账号页 / 控制器页 / 设置页

- 删除 `ui/account` 整包 10 个文件（旧 AccountUI、旧 CreateAccountDialog、外置登录服务器管理、账户列表适配器、旧皮肤 / 登录弹窗）与 `ui/controller` 整包 12 个文件（旧 ControllerUI 及其管理 / 下载 / 仓库 / 上传页与适配器、弹窗），删除 `ui/setting` 下旧 SettingUI、启动器设置页、插件管理页与适配器；共 26 个源文件，约 8600 行。
- 同步删除仅被这些旧页使用的 28 个布局（`ui_account`、`ui_controller`、`ui_setting`、`dialog_create_account`、`view_create_account_*`、`page_controller_*` 等）。
- 保留仍被新界面引用的 `ui/setting/AboutPage.kt`（关于页内容）、`VersionSettingPage.kt`（版本设置）与 `SettingGroup.kt`（版本设置分组枚举）。
- 主界面页位 9 → 6（首页 / 版本管理 / 联机 / 版本 / 下载 / 我的），`UIManager` 去掉 `controllerUI`、`settingUI`、`accountUI` 三个访问器；`MainActivity.pageSelectedListener` 页位同步改为 0/3/4/5。
- 旧入口全部改走 GCL 深色推入页，不再有白底 Material 旧页可进：`openAccount()` → `GclRouter.openAccount()`（登录弹窗统一为 `GclLoginDialog`，离线账户页内深色输入框创建）；`openSettings()` → `GclRouter.openMoreSettings()`；`openController()`、版本设置「安装 / 编辑控制器」→ `GclRouter.openKeys()`；启动前未选账户的提示跳转 `Versions.ensureSelectedAccount` → `GclRouter.openAccount()`。
- `GclLoginDialog` 登录成功回调中去掉对已删除 `UIManager.accountUI.loadAccounts()` 的调用。
- 旧 `CreateAccountDialog`（微软 / 外置登录白底弹窗）随旧账号页一起删除：它只被旧 AccountUI 与其服务器列表调用，新界面登录已由深色 `GclLoginDialog` 承担。

### 英文词条 · 含变量拼接串

- 新增含变量模板词条表 `assets/gclui_i18n_en_patterns.tsv`（80 条，左右两列 TAB 分隔，占位符 `{0}` `{1}`，`\n` 表示换行）与纯 JVM 引擎 `GclI18nPatterns`：把中文模板编成锚定正则，变量槽按非贪婪捕获后回填进英文模板。
- `GclText.t()` 与 `GclText.localize()` 在静态词条精确未命中时再走模板匹配（如「已切换为「默认」」→ `Switched to "默认"`、「确定删除「X」？删除后无法恢复。」→ `Delete "X"? This cannot be undone.`），调用方无需改写任何拼接串；非中文串快速跳过，已是英文的文本不会二次替换。
- 新增纯 JVM 回归测试 `GclTextPatternTest`：条目数 ≥ 76、两列格式、译文不含中文、占位符左右一致、变量回填与多行模板可用。

### 键位页拖拽编辑

- `gclui/GclKeysPage.kt` 已内置真实拖拽编辑器 `GclKeyEditorView` + `GclKeyGeometry`（按键画布上按住拖动改位置、拖右下角圆点改大小、松手 `controller.saveToDisk()` 落盘），另有纯 JVM 几何测试 `GclKeyGeometryTest`；本版保留并随旧 ControllerUI 删除后成为唯一键位入口。
- 修复（模拟器实测发现）：键位页编辑器画布整块空白。根因是按键子视图原本在 `GclKeyEditorView.onSizeChanged` 里才 `addView`，此时正处于 layout 过程，新加的子视图当次量不到尺寸；改为构造期就建好按键子视图，`onLayout` 内按画布真实宽高直接 `layout` 定位。
- 修复（模拟器实测发现）：置入子视图后背景底图不显示、子视图仍按 0 尺寸布局。根因是重写 `onMeasure` 时未调用 `super.onMeasure`，背景 `ImageView` 量得 0×0；改为 `onMeasure` 显式测量背景底图。
- 修复（模拟器实测发现）：按键文字被裁、小键文字换行溢出。`onLayout` 对每个按键盒子先 `measure(EXACTLY)` 再 `layout`，文字改单行自适配字号（上限 12sp、下限 6sp，放不下按宽度省略），并去掉字体上下留白（includeFontPadding=false）。
- 修复（模拟器实测发现）：缩放手柄压住右下角按键文字。手柄由 22dp 收到 16dp、圆角 8dp、负边距 −4dp；文字区右边留 8dp、下边留 6dp。

## 说明

- 适用于 Android 9 及以上（arm64-v8a）；Java 运行时按需下载。
- 首发包（versionCode 100021）历史实测记录见提交 `4580ada`；本包为改号 + 清三旧页 + 英文模板 + 键位编辑器三轮修复后的重发包，以 CI 单测与构建为准。
- 本包 x86_64 测试包（83,206,568 B，SHA-256 `dd6e29054243b6cc9bdd511c77f9aabd9c3017c42335a8d06d859c6ebecd7b1f`）在 L122222 模拟器（Android 9，900×1600 / density 320）完成复测：首启协议 → 存储权限 → 运行环境安装 → 悬浮球 → 首页 → 五标签（游戏 / 版本 / 下载 / 联机 / 我的）→ 账号页 → 外观与贴图页 → 设置 → 关于页（GV1.0.21 (100020)）→ 强制结束重开，logcat 无 FATAL；键位布局页背景底图显示、按键文字单行不换行、缩放手柄不压字；拖拽改位置、拖手柄改大小、退出重进与覆盖升级后位置与大小均保留。未覆盖：`manage` 各页跳转下载（需已装版本/模组数据触发；`MainActivity` 未导出，shell 无法直接投递 `open_download_panel` extra）、arm64 真机。
