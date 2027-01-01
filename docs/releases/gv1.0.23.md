# GCL GV1.0.23（GV1.0.22 之后的小补丁）

发布日期：2027-01-01
构建号：**versionCode 100023**（`versionName = GV1.0.23`）
安装包：`GCL-GV1.0.23-arm64-v8a.apk`（Android 9+，arm64-v8a）

## 新增

- **在线建筑库**（「我的 → 建筑列表 → 在线建筑库」）：读取 GCL 官网托管的 **GCL 开源结构库**索引 `buildings/index.json`，列出条目名称、分类、大小与许可；点条目确认（显示文件、许可、来源）后下载到本机建筑库，写入前自动核对 **SHA-256**，不符拒绝写入。
- **GCL 开源结构库 1.0**（29 条，官网 <https://gclteam.github.io/GCL-MC/buildings/> 托管）：
  - `Schem-at/Nucleation`（MIT）25 条 `.schem` / `.litematic`：机械与活塞、组合逻辑、模拟电路、时序电路、计算红石、RISC-V CPU、展示；
  - `OpenBagTwo/Schematics`（AGPL-3.0，转载须署名原作者并同许可证）4 条 `.litematic`：建筑·投影。
  - 官网同时托管 29 个结构文件（121,238 字节）与整包 `GCL-OpenStructures-1.0.zip`（118,798 字节，含来源与许可说明 README）。
- 下载落地按条目的分类建子文件夹（如 `建筑库/机械与活塞/piston_door2x2.schem`），与结构包 zip 内目录一致，建筑列表直接按分类显示。
- 读索引与下结构文件都走 **直连 → 镜像**：官网 Pages 直连失败时依次尝试 `raw.githubusercontent.com`（gh-pages 分支）、`ghproxy.net` 代理、`gh-proxy.com` 代理、jsDelivr。
- 读取失败页新增「重新加载」入口；同一条目下载中重复点按只提示「正在下载中」，不重复起下载。

## 修复（首发包 GV1.0.23 重打）

首发包（2027-01-01 10:54 发布）的在线建筑库下载地址拼接有误，实测 29 条全部无法下载；本包为修正后的重发包，版本号仍为 GV1.0.23（小补丁在原版本上重发，不另起新版本号）：

- **下载地址少 `files/` 一层**：`index.json` 的 `file` 字段相对 `buildings/files/` 目录（如 `mechanical/piston_door2x2.schem`），首发包直接拼在 `buildings/` 后，29 条直连全部 404。现统一拼 `buildings/files/`。
- **含空格文件名未编码**：`OpenBagTwo` 的 4 条 `.litematic` 文件名含空格（如 `AChromoss v0.4.litematic`），原样拼 URL 被服务端回 400。现逐段做百分号编码（空格 → `%20`）。
- **镜像回退无效**：`ghproxy.net` / `gh-proxy.com` 只代理 `github.com` 与 `raw.githubusercontent.com`，不代理 `*.github.io`（实测分别 403 / 404），首发包的镜像对结构库不起作用。现镜像改走 `raw.githubusercontent.com/.../gh-pages/...` 与 jsDelivr。
- **索引无镜像回退**：首发包只直连官网 Pages 取索引，现索引同样走直连 + 镜像。
- 地址规则抽到纯 JVM 的 `GclBuildingLib`，新增单元测试 `GclBuildingLibTest`（6 条：`files/` 前缀、空格编码、镜像顺序、索引地址、逐段编码、分类目录名清洗）。

## 验证

- 云主机按 App 相同的地址规则（`GclBuildingLib.fileUrls`）用脚本逐条拉取线上 29 条：直连 **29/29** 成功，字节数与 SHA-256 全部与 `index.json` 一致；含空格的 `AChromoss v0.4.litematic` 与普通条目在 4 个镜像上均回 200。
- 对照旧规则：`buildings/mechanical/piston_door2x2.schem` 回 404；含空格地址经 Java `HttpURLConnection` 请求回 400。
- 模拟器实测结果见 `docs/GV1.0.2-工作记录.md`。

## 说明

- 电脑版本次不随包更新，最新仍为 1.8.2（Windows MSI / 便携 zip、macOS arm64 DMG，见 Release `v1.8.2`）。
- 结构文件来源与许可证：`Schem-at/Nucleation`（MIT）与 `OpenBagTwo/Schematics`（AGPL-3.0）；条目来源、许可证与原作者署名要求写入 `index.json` 每个条目字段，整包附 README。
