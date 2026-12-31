# GCL GV1.0.1 工作记录（2026-12-31）

## 口径

按用户手写计划 P60/P61 与 28 道选择题答复执行；STYLE-LOCK 见会话目录 `STYLE-LOCK.md`。

## 已提交代码

| 提交 | 内容 |
|---|---|
| `1a0c0bb` | 上游 FCL 1.3.5.4/1.3.5.5 修复合入（模组搜索增强、native 致命错误转发、下载页分页修复、LogWindow 重写、`MainActivity` 退出改 `finishAffinity()` 等）；下载中心重写（GclSitesUI：搜索 + 四类 + Modrinth/CurseForge 双源 + MC 百科中文补全 + 版本选择 + 选实例 + 入队，站点卡保留下方，右上角任务入口）；新增下载任务页 GclDownloadsPage（「我的」页同步加一行入口）；模组页搜索 + 长按删除；外观页 UI 缩放六档（UiScale）；首页轮播圆点固定槽位居中 + 单页不显示 |
| `f0ab1d0` | 下载中心加「导入整合包文件（.mrpack / .zip）一键建实例」（MainActivity SAF 选择 → ModpackInstaller 手动整合包任务 → GclDialog 进度/结果弹窗）；模组页加「打开 mods 目录」（GclFilesPage）；新增插件管理页 GclPluginsPage（PluginManager 插件列表开关 + 在线获取入口），设置主页「系统」分组加入口 |
| `08009a7` | 修三处编译错误（`repository.versions` 判断、`R` 导入、`View.post`） |

## EVIDENCE

- 产物：远端 `GCLTeam/GCL-MC` main 至 `08009a7`；GitHub Actions 运行 `52974258473`（workflow_dispatch，非 tag 不发 Release）结论 success，单元测试与 arm64-v8a release APK 均通过并上传 artifact `gcl-release-arm64-v8a`。
- 验证：仅 CI 编译 + 单测；**未在模拟器安装运行**，UI 行为未实测。
- 证据：Actions run 52974258473 success；前两次 run 52973017806 success（1a0c0bb）、52973586587 failure（f0ab1d0，日志三条编译错误已在 08009a7 修复）。

## 未完成（如实）

1. 模拟器（L122222，离线 tester）装包实测未做；未打 tag、未发 GV1.0.1 Release。
2. 下载任务页缺暂停/重试（TaskExecutor 仅支持取消）。
3. 模组页「检查更新一键升级」未做。
4. EasyTier 与陶瓦并列切换入口未做（仍在旧联机页 / Terracotta 库）。
5. ZL2 键位导入入口未接进 GclKeysPage（LayoutConverter 已有）。
6. 旧 FCL 下载页（DownloadPage 等）代码未删除（仍被旧 UI 路由/整合包旧流程引用）。
7. 官网版本号与下载链接未改（等新 Release 资产出来再同步，避免死链）。
8. GRAPHITE 文档（未完成清单、状态页）与 graphite-docs.ps1 / graphite-lint.ps1 未更新。
