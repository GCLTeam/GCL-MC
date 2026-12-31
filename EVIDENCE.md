# EVIDENCE · GV1.0.1（第六批修复，2026-12-31）

产物：GCL 安卓 APK（Release `gv1.0` 资产 `GCL-GV1.0-arm64-v8a.apk`，82,269,926 B，SHA256 `3860e6396f9d8a7f24d1ab3ba517f73752b8459a4b47f3ac83764ce39b8df53a`；`SHA256SUMS.txt` 90 B，sha256 `f86b73441879f94e1702ddf48ab4124b3c8e7df9f8e7a40998a98021408b1985`）；文档 `docs/GV1.0-复验缺陷清单.md` @ 17,287 B（回写第六批修复表与真机阻塞记录）。
验证：CI 52932094360（main `c764da1`）success，`Unit tests` 步 BUILD SUCCESSFUL（含新增纯 JVM 回归测试 `GclKeyGeometryTest`），`Build arm64-v8a release APK` 步 BUILD SUCCESSFUL；`gh release view gv1.0` 回读资产名/大小与上文一致，下载回读 SHA256 与本地构建产物 `/tmp/gv106/GCL-GV1.0-arm64-v8a.apk` 一致；`git rev-parse HEAD` = `origin/main` = `c764da1`。**云手机真机复验未执行**：账号「用户aaaenAMo8」云手机体验资格已到期、旧会话已关闭，重开两处入口均被拦，今日签到奖励不含云手机体验资格，未点付费入口。
证据：`F:\GCL\_docs\v1.8\evidence\云手机GV1.0复验-2026-12-27\云手机GV1.0复验-20261231` @ 971,463 B（3 张 PNG：旧会话已关闭 / 体验资格已到期 / 今日签到奖励面板，共 968,083 B ＋ `走查记录.md` 3,380 B）；本行文档与证据均在 Windows 本机落盘核对。
未验证：固定 10 步未在第六批包上跑（新包未装机）；崩溃页「重启游戏」一键重进、键位页拖拽/缩放/保存、微软/外置登录深色弹窗均未上真机；版本号按 S 拍板保持 GV1.0（100000）未升；precheck 未跑（仓库无该脚本）。
