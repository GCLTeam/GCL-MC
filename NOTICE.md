# NOTICE · 署名与商标声明

GCL（Graphite Craft Launcher）以 GNU General Public License v3.0 发布。本项目基于以下开源项目与社区成果，在此逐项署名致谢。完整协议全文见 [LICENSE](LICENSE)。

## 开源项目署名

| 项目 | 作者 / 维护者 | 许可 | GCL 中的使用 |
|---|---|---|---|
| [Fold Craft Launcher](https://github.com/FCL-Team/FoldCraftLauncher) | FCL-Team 及贡献者 | GPL-3.0 | GCL 的直接上游基线（FCL 1.3.5.3）。启动内核、版本管理、插件系统、资源库、触控与界面基础均来自 FCL |
| [ZalithLauncher](https://github.com/ZalithLauncher) / [ZalithLauncher 2](https://github.com/ZalithLauncher/ZalithLauncher2) | MovTery 及贡献者 | GPL-3.0 | 功能方向与界面设计参考（版本管理、资源下载、配色主题、渲染器、多人联机、触控布局格式）。GCL 与 ZalithLauncher 1 / 2 无从属关系，也未复制其图标、名称或商标 |
| [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher) | PojavLauncherTeam 及贡献者 | GPL-3.0 | Minecraft: Java Edition 移动端运行时核心（经 FCL 间接包含） |
| [HMCL](https://github.com/HMCL-dev/HMCL) / HMCLCore | Hello Minecraft! Launcher 作者及贡献者 | GPL-3.0 | 版本管理与下载核心（经 FCL 间接包含） |
| [Terracotta](https://github.com/burningtnt/Terracotta) | Terracotta 作者及贡献者 | MIT | 多人联机组件（经 FCL 间接包含） |
| [MobileGlues](https://github.com/MobileGL-Dev/MobileGlues) | MobileGlues 作者及贡献者 | LGPL-2.1 | OpenGL 4.0 渲染器插件（随 FCL 基线提供） |
| [GL4ES](https://github.com/ptitSeb/gl4es) | ptitSeb 及贡献者 | MIT | OpenGL 1.x/2.x 转译渲染器（经 FCL 间接包含） |
| [Zink](https://gitlab.freedesktop.org/mesa/mesa) / Mesa 及 Freedreno、Panfrost | Mesa 项目及贡献者 | 多种开源许可（MIT / Apache-2.0 等） | Vulkan 上的 OpenGL 实现与开源 GPU 驱动（经 FCL 间接包含） |
| LWJGL | LWJGL 团队及贡献者 | BSD-3-Clause | Java 游戏库与原生库（随 FCL 基线提供） |
| JNA | JNA 作者及贡献者 | LGPL-2.1 / Apache-2.0 | Java 原生访问（经 FCL 间接包含） |
| AndroidX、Kotlin、Room、Gson 等依赖库 | 各自作者与贡献者 | Apache-2.0 等 | 应用依赖，完整列表见 Gradle 依赖声明与各模块许可文件 |

> 以上为 GCL 1.0.0 基线所涉及的主要项目；应用内「关于 → 开源许可」列有完整依赖许可文本。

## 开源结构库（官网托管的在线建筑库数据）

GCL 开源结构库（`website/buildings/`，官网 <https://gclteam.github.io/GCL-MC/buildings/>，随 GV1.0.23 上线）收录的结构文件均来自允许再分发的开源仓库；逐条来源、许可证与原作者署名要求写入 `index.json` 各条目字段（`source` / `sourceUrl` / `license`）与整包 `GCL-OpenStructures-1.0.zip` 内的 README：

| 项目 | 作者 / 维护者 | 许可 | 收录内容 |
|---|---|---|---|
| [Schem-at/Nucleation](https://github.com/Schem-at/Nucleation) | Schem-at 及贡献者 | MIT | 25 条 `.schem` / `.litematic`：机械与活塞、组合逻辑、模拟电路、时序电路、计算红石、RISC-V CPU、展示 |
| [OpenBagTwo/Schematics](https://github.com/OpenBagTwo/Schematics) | OpenBagTwo | AGPL-3.0 | 4 条 `.litematic`（建筑投影）；转载须署名原作者并采用同一许可证 |

## 商标声明

- GCL 是独立开源项目，与 Mojang Studios、Microsoft、NetEase 及其关联公司**无从属、赞助或认可关系**。
- Minecraft 是 Mojang Studios 的商标。本启动器不附带任何游戏文件，所有游戏资源均需以用户本人的合法账号下载。
- 文中出现的其他项目名称与商标归各自所有者所有，仅用于说明来源与致谢。

## 修改说明（GPL-3.0 要求）

GCL 相对于上游 Fold Craft Launcher 1.3.5.3 的修改：应用名称与包名（`com.gcl.launcher`）、图标、配色、版本号、中英文欢迎与协议文案、本仓库的 README / NOTICE / 更新日志与官网源码。GCL 1.1 起的新增修改将记录在 [GCL-CHANGELOG.md](GCL-CHANGELOG.md) 中，修改后的源码随本仓库一并公开。