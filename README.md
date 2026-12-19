# GCL 官网 · 多页静态工程（v1.3）

方向：v9「放大的 iOS 26」浅色（用户已确认）。纯静态 HTML / CSS / JS，无构建依赖。

## 页面
中文（根目录）
- `index.html` — 概览：首屏三机扇形、四格数据、01–04 索引、六组交替图文、CTA
- `download.html` — 下载中心：豆包分享链接说明、iOS 分段控件筛选、SHA-256 复制、三入口
- `patches.html` — 补丁中心：四条原则、已安装/可用列表、patch.json（1.1.0-alpha 示例）
- `credits.html` — 开源许可：GPL-3.0 说明、鸣谢、商标声明
- `changelog.html` — 更新日志（v1.1 新增）：分段筛选 全部 / 启动器 / 官网 / 计划
- `contribute.html` — 贡献指南（v1.1 新增）：四种参与方式、反馈需带信息、GPL-3.0 贡献说明

英文（`en/`，v1.1 新增，与中文一一对应，导航 `中文` 回链）
- `en/index.html` `en/download.html` `en/patches.html` `en/credits.html` `en/changelog.html` `en/contribute.html`

随附文件
- `LICENSE` — GPL-3.0 全文
- `NOTICE.md` — FCL / ZalithLauncher 1·2 / PojavLauncher / HMCLCore / Terracotta / MobileGlues 署名与商标声明

## v1.3 变更
- 主下载入口改为 GitHub Releases 直链（APK）；首页/下载页/页脚提示改为「GitHub Releases 为主、豆包分享链接为镜像」；下载入口卡片 GitHub 前置

## v1.1 变更
- 修复失效入口与占位按钮：`data-soon` 点击弹 Toast，不再死链
- 下载链接说明：开发者本人没有服务器，官网文件均通过豆包分享链接提供（首页、下载页、页脚、英文页均有）
- 下载页「官网直链」更名「豆包分享链接」，直达 APK
- GitHub Releases 入口：仓库公开前为占位按钮（不编造仓库地址）
- 新增更新日志页、贡献指南、中英双语

## 动效（滚动驱动，不是 PPT）
- 顶部 2px 滚动进度条；导航滚动后玻璃加深
- IntersectionObserver 出场：指数缓出 `cubic-bezier(.16,1,.3,1)` + 逐项延迟 + 左右/缩放变体
- 首屏手机扇形入场（`fanL / fanM / fanR`），滚动时内层图片视差（rAF + 0.1 平滑跟随）
- 六组图文左右交替滑入；手机卡片滚动视差
- 下载页 / 更新日志分段控件弹簧滑块 + 列表逐行回落；SHA-256 一键复制 + Toast
- 小屏（≤860px）底部 iOS 玻璃胶囊标签栏；`prefers-reduced-motion` 全部降级

## 本地预览
```bash
cd website && python3 -m http.server 8080
# 打开 http://localhost:8080/ ；英文 http://localhost:8080/en/
```

## 待接真数据（当前占位）
- GitHub 仓库地址（"GitHub Releases" 卡片为 `data-soon` 占位，仓库公开后替换为真实 Releases 链接）
- 官网正式域名（QQ 频道资料里的官网地址暂空）
- 渲染器 / 驱动 / 运行环境真实直链（1.0.0 阶段指向 QQ 频道群文件说明）
- 补丁列表与 `patch.json` 为 1.1.0-alpha 频道示例内容