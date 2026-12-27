# EVIDENCE · GV1.0.1（第四/五批修复，2026-12-27）

产物：GCL 安卓 APK（Release gv1.0 资产 `GCL-GV1.0-arm64-v8a.apk`，82,254,258 B，SHA256 `1f571f0dbf36268f3d4731c0cccaf2254620aa31c8178e731bd3620efcf13a7b`）；文档 `docs/GV1.0-复验缺陷清单.md` @ 13,769 B（回写第四/五批修复表与真机结论）。
验证：CI 52062162629（第四批）、CI 52067721334（第五批）均 success；单元测试 `VulkanCrashDetectorTest`、`GclArtSelectionTest` 通过；云手机小米 5X 装第五批包真机复验：主页 5 张缩略图各异 → 继续游戏 → 进入游戏 → Mojang 进度屏 → Minecraft 26.4.1 主菜单（连续两次）；设置页渲染器 `MobileGlues (OpenGL 4.0)`；设置/账户/键位/关于四页首条内容完整不被顶栏遮挡。
证据：`F:\GCL\_docs\v1.8\evidence\云手机GV1.0复验-2026-12-27\第五批复验-2026-12-27`（72 张 PNG @ 14,615,157 B）@ 14,615,157 B；未 push 前本地 commit `29c549f`（docs 回写）。
未验证：固定 10 步未全跑完；`GclKeysPage` 自定义拖拽编辑未内置（功能降级）；微软/外置登录弹窗仍为旧 FCLDialog；版本号仍 GV1.0 (100000)；崩溃页「重启游戏」点击回主页后需再点继续游戏；`GclGlass` 性能未量化；precheck 未在本机跑（仓库无该脚本）。
