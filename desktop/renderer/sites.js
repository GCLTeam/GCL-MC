'use strict';
// 站点大全（9 站、6 分类），与手机端一致；点击走 shell.openExternal（主进程只放行 http/https）。
window.GCL_SITES = [
  { name: '爱发电', host: 'afdian.com', url: 'https://afdian.com', cat: '创作者', desc: '创作者赞助与社区支持平台，可关注 GCL 相关创作者。' },
  { name: 'BBSMC', host: 'bbsmc.net', url: 'https://bbsmc.net', cat: '社区', desc: '中文 Minecraft 社区，讨论整合包、模组与服务器。' },
  { name: 'Planet Minecraft', host: 'planetminecraft.com', url: 'https://www.planetminecraft.com', cat: '社区', desc: '国际社区，作品分享、皮肤、地图与服务器列表。' },
  { name: 'MinecraftMaps', host: 'minecraftmaps.com', url: 'https://www.minecraftmaps.com', cat: '地图', desc: '大量可下载的冒险、解谜与建筑地图。' },
  { name: 'MC 百科', host: 'mcmod.cn', url: 'https://www.mcmod.cn', cat: '模组', desc: '中文模组与整合包资料库，版本与配方信息齐全。' },
  { name: 'Modrinth', host: 'modrinth.com', url: 'https://modrinth.com', cat: '模组', desc: '现代开源模组、整合包、资源包与光影平台。' },
  { name: 'CurseForge', host: 'curseforge.com', url: 'https://www.curseforge.com/minecraft', cat: '模组', desc: '规模庞大的模组与整合包托管平台。' },
  { name: 'Minecraft Wiki', host: 'minecraft.wiki', url: 'https://minecraft.wiki', cat: '百科', desc: '社区维护的 Minecraft 综合百科。' },
  { name: 'Minecraft 官网', host: 'minecraft.net', url: 'https://www.minecraft.net/zh-hans', cat: '百科', desc: 'Minecraft 官方新闻、版本公告与购买入口。' },
];