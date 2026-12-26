'use strict';
/*
 * GCL Desktop 网络层（Node 22 自带 fetch，无第三方包）：下载安装 / 加载器 / 整合包 / Modrinth /
 * 账号（离线 · 微软设备码 · 外置 authlib-injector）/ 外观贴图 / 配置单源。
 * 所有函数要么返回结果、要么抛带中文说明的 Error；不弹窗、不写日志到控制台以外的地方。
 */

const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const E = require('./engine.js');

const UA = 'GCL/1.8.1 (gclteam.github.io/GCL-MC)';
const MANIFEST_URL = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';

// ───────────────────────────── 通用 HTTP ─────────────────────────────

async function httpJson(url, opts = {}) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), opts.timeoutMs || 30000);
  try {
    const res = await fetch(url, { headers: { 'User-Agent': UA, Accept: 'application/json', ...(opts.headers || {}) }, method: opts.method || 'GET', body: opts.body, signal: ctrl.signal });
    const text = await res.text();
    if (!res.ok) throw new Error(`HTTP ${res.status}：${url} ${text.slice(0, 120)}`);
    try { return JSON.parse(text); } catch (_) { throw new Error('返回不是 JSON：' + url); }
  } finally { clearTimeout(timer); }
}

function sha1File(p) { return crypto.createHash('sha1').update(fs.readFileSync(p)).digest('hex'); }
function sha512Buf(b) { return crypto.createHash('sha512').update(b).digest('hex'); }

/** 下载单文件到 dest：先写 .tmp，校验 sha1（若给出）通过后改名；失败不留半成品。 */
async function downloadFile(urls, dest, sha1, opts = {}) {
  const list = Array.isArray(urls) ? urls : [urls];
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  if (fs.existsSync(dest)) {
    const stt = fs.statSync(dest);
    if (stt.size > 0 && (!sha1 || opts.quick || sha1File(dest) === sha1.toLowerCase())) return { path: dest, bytes: stt.size, cached: true };
  }
  let lastErr = null;
  for (const url of list) {
    const tmp = dest + '.gcltmp';
    try {
      const ctrl = new AbortController();
      const timer = setTimeout(() => ctrl.abort(), opts.timeoutMs || 120000);
      let res;
      try { res = await fetch(url, { headers: { 'User-Agent': UA }, signal: opts.signal || ctrl.signal }); } finally { clearTimeout(timer); }
      if (!res.ok) throw new Error('HTTP ' + res.status);
      const buf = Buffer.from(await res.arrayBuffer());
      if (sha1 && crypto.createHash('sha1').update(buf).digest('hex') !== sha1.toLowerCase()) {
        throw new Error('sha1 校验不符：' + path.basename(dest));
      }
      fs.writeFileSync(tmp, buf);
      fs.renameSync(tmp, dest);
      return { path: dest, bytes: buf.length, cached: false, url };
    } catch (e) {
      try { fs.rmSync(tmp, { force: true }); } catch (_) { /* ignore */ }
      lastErr = e;
      if (opts.signal && opts.signal.aborted) break;
    }
  }
  throw new Error('下载失败：' + path.basename(dest) + '（' + (lastErr ? lastErr.message : '无可用地址') + '）');
}

/** BMCLAPI 镜像地址（原版官方地址 → 镜像）；mirror=false 时只用官方。 */
function mirrorUrls(url, mirror) {
  const out = [url];
  if (mirror) {
    const m = url
      .replace('https://piston-meta.mojang.com', 'https://bmclapi2.bangbang93.com')
      .replace('https://piston-data.mojang.com', 'https://bmclapi2.bangbang93.com')
      .replace('https://launchermeta.mojang.com', 'https://bmclapi2.bangbang93.com')
      .replace('https://resources.download.minecraft.net', 'https://bmclapi2.bangbang93.com/assets')
      .replace('https://libraries.minecraft.net', 'https://bmclapi2.bangbang93.com/maven');
    if (m !== url) out.unshift(m);
  }
  return out;
}

async function pool(tasks, concurrency, onProgress) {
  let i = 0; let done = 0; const errs = [];
  const total = tasks.length;
  async function worker() {
    while (i < total) {
      const idx = i++;
      try { await tasks[idx](); } catch (e) { errs.push(e); }
      done++;
      if (onProgress) onProgress(done, total);
    }
  }
  await Promise.all(Array.from({ length: Math.min(concurrency, total || 1) }, worker));
  if (errs.length) throw errs[0];
  return done;
}

// ───────────────────────────── 版本清单 / 原版安装 ─────────────────────────────

let manifestCache = { time: 0, data: null };
async function getManifest(force = false) {
  if (!force && manifestCache.data && Date.now() - manifestCache.time < 10 * 60 * 1000) return manifestCache.data;
  const m = await httpJson(MANIFEST_URL);
  manifestCache = { time: Date.now(), data: m };
  return m;
}

async function listRemoteVersions() {
  const m = await getManifest();
  return (m.versions || []).map((v) => ({ id: v.id, type: v.type, releaseTime: v.releaseTime, url: v.url }));
}

/**
 * 安装原版版本（Mojang 清单）：json → client jar → libraries → natives → assets（sha1 校验，镜像可兜底）。
 * onProgress({phase, done, total})；失败抛错并保留已完成文件（下次重跑跳过已通过校验的文件）。
 */
async function installVersion(gameDir, versionId, opts = {}) {
  const mirror = !!opts.mirror;
  const onProgress = opts.onProgress || (() => {});
  const manifest = await getManifest();
  const entry = (manifest.versions || []).find((v) => v.id === versionId);
  if (!entry) throw new Error('版本清单里没有：' + versionId);
  const detail = await httpJson(mirror ? mirrorUrls(entry.url, true)[0] : entry.url);
  const vdir = path.join(gameDir, 'versions', versionId);
  fs.mkdirSync(vdir, { recursive: true });
  const jsonPath = path.join(vdir, `${versionId}.json`);
  // 期 F 复查修：版本 JSON 最后写——中途失败不会在版本列表里留下一个半装好的版本
  const libDir = path.join(gameDir, 'libraries');
  const tasks = [];
  const os_ = E.osName(); const arch = E.archName();
  if (detail.downloads && detail.downloads.client) {
    const c = detail.downloads.client;
    tasks.push(() => downloadFile(mirrorUrls(c.url, mirror), path.join(vdir, `${versionId}.jar`), c.sha1, opts));
  }
  const nativesDir = path.join(vdir, `natives-${os_}`);
  for (const lib of detail.libraries || []) {
    if (!E.rulesAllow(lib.rules, os_, arch)) continue;
    const art = lib.downloads && lib.downloads.artifact;
    if (art && art.path && art.url) {
      const dest = path.join(libDir, art.path);
      tasks.push(async () => { await downloadFile(mirrorUrls(art.url, mirror), dest, art.sha1, opts); });
    } else if (lib.name && !lib.downloads) {
      const rel = E.mavenToPath(lib.name);
      const base = (lib.url || 'https://libraries.minecraft.net/').replace(/\/?$/, '/');
      if (rel) tasks.push(async () => { await downloadFile(mirrorUrls(base + rel, mirror), path.join(libDir, rel), null, opts); });
    }
    const nat = lib.natives && lib.natives[os_];
    if (nat) {
      const classifier = nat.replace(/\$\{arch\}/g, arch === 'x86' ? '32' : '64');
      const cls = lib.downloads && lib.downloads.classifiers && lib.downloads.classifiers[classifier];
      if (cls && cls.url) {
        const dest = path.join(libDir, cls.path);
        tasks.push(async () => {
          await downloadFile(mirrorUrls(cls.url, mirror), dest, cls.sha1, opts);
          E.extractNatives(dest, nativesDir);
        });
      }
    }
  }
  onProgress({ phase: 'libraries', done: 0, total: tasks.length });
  let assetCount = 0;
  await pool(tasks, opts.concurrency || 16, (d) => onProgress({ phase: 'libraries', done: d, total: tasks.length }));
  // 资源（assets）：index → objects/<前2位>/<hash>；体积大，逐批并发
  if (detail.assetIndex && detail.assetIndex.url) {
    const idx = await httpJson(mirror ? mirrorUrls(detail.assetIndex.url, true)[0] : detail.assetIndex.url);
    fs.mkdirSync(path.join(gameDir, 'assets', 'indexes'), { recursive: true });
    fs.writeFileSync(path.join(gameDir, 'assets', 'indexes', `${detail.assetIndex.id}.json`), JSON.stringify(idx));
    const objs = Object.values(idx.objects || {});
    assetCount = objs.length;
    const atasks = objs.map((o) => async () => {
      const dest = path.join(gameDir, 'assets', 'objects', o.hash.slice(0, 2), o.hash);
      if (fs.existsSync(dest) && fs.statSync(dest).size === o.size) return;
      await downloadFile(mirrorUrls('https://resources.download.minecraft.net/' + o.hash.slice(0, 2) + '/' + o.hash, mirror), dest, o.hash, { ...opts, timeoutMs: 120000 });
    });
    onProgress({ phase: 'assets', done: 0, total: atasks.length });
    await pool(atasks, opts.concurrency || 16, (d) => onProgress({ phase: 'assets', done: d, total: atasks.length }));
  }
  fs.writeFileSync(jsonPath, JSON.stringify(detail, null, 2));
  onProgress({ phase: 'done', done: 1, total: 1 });
  return { versionId, jsonPath, libraries: tasks.length, assets: assetCount };
}

// ───────────────────────────── Fabric 加载器 ─────────────────────────────

async function fabricLoaderVersions(mcVersion) {
  const arr = await httpJson(`https://meta.fabricmc.net/v2/versions/loader/${encodeURIComponent(mcVersion)}`);
  return (arr || []).map((x) => ({ version: x.loader && x.loader.version, stable: !!(x.loader && x.loader.stable) }));
}

async function installFabric(gameDir, mcVersion, loaderVersion, opts = {}) {
  const profile = await httpJson(`https://meta.fabricmc.net/v2/versions/loader/${encodeURIComponent(mcVersion)}/${encodeURIComponent(loaderVersion)}/profile/json`);
  if (!profile || !profile.id) throw new Error('Fabric 返回的 profile 无效');
  const vdir = path.join(gameDir, 'versions', profile.id);
  fs.mkdirSync(vdir, { recursive: true });
  const p = path.join(vdir, `${profile.id}.json`);
  fs.writeFileSync(p, JSON.stringify(profile, null, 2));
  if (opts.installLibraries !== false) {
    // Fabric 的库都不带 downloads，用 maven.url 逐个下（失败不拦：启动时会明确报缺哪个库）
    const libDir = path.join(gameDir, 'libraries');
    const tasks = [];
    for (const lib of profile.libraries || []) {
      const rel = E.mavenToPath(lib.name);
      if (!rel) continue;
      const base = (lib.url || 'https://maven.fabricmc.net/').replace(/\/?$/, '/');
      tasks.push(async () => { await downloadFile(base + rel, path.join(libDir, rel), null, { timeoutMs: 60000 }); });
    }
    await pool(tasks, 8);
  }
  return { id: profile.id, jsonPath: p, mainClass: profile.mainClass };
}

// ───────────────────────────── 整合包（.mrpack） ─────────────────────────────

async function installMrpack(gameDir, mrpackPath, opts = {}) {
  const entries = E.readZip(fs.readFileSync(mrpackPath));
  const idxEntry = entries.find((e) => e.name === 'modrinth.index.json');
  if (!idxEntry) throw new Error('不是有效的 .mrpack：缺少 modrinth.index.json');
  const idx = JSON.parse(idxEntry.data.toString('utf8'));
  const onProgress = opts.onProgress || (() => {});
  const files = idx.files || [];
  const tasks = files.map((f) => async () => {
    if (!E.safeZipEntry(f.path) || !E.toPosix(f.path)) throw new Error('整合包里有越界路径：' + f.path);
    const dest = path.join(gameDir, f.path);
    const sha1 = (f.hashes && f.hashes.sha1) || null;
    await downloadFile(f.downloads || [], dest, sha1, { ...opts, timeoutMs: 180000 });
  });
  let done = 0;
  onProgress({ phase: 'files', done: 0, total: tasks.length || 1 });
  await pool(tasks, opts.concurrency || 8, (d) => onProgress({ phase: 'files', done: d, total: tasks.length || 1 }));
  for (const prefix of ['overrides/', 'client-overrides/']) {
    for (const e of entries) {
      if (!e.name.startsWith(prefix) || e.name.endsWith('/')) continue;
      const rel = e.name.slice(prefix.length);
      if (!E.safeZipEntry(rel)) continue;
      const dest = path.join(gameDir, rel);
      fs.mkdirSync(path.dirname(dest), { recursive: true });
      fs.writeFileSync(dest, e.data);
      done++;
    }
  }
  onProgress({ phase: 'done', done: 1, total: 1 });
  return { name: (idx.name || '').toString(), files: files.length, overrides: done, versionId: idx.dependencies && idx.dependencies.minecraft };
}

// ───────────────────────────── Modrinth 公开接口 ─────────────────────────────

async function modrinthSearch(query, opts = {}) {
  const facets = [];
  facets.push(['project_type:' + (opts.type || 'mod')]);
  if (opts.loader) facets.push([`categories:${opts.loader}`]);
  if (opts.gameVersion) facets.push([`versions:${opts.gameVersion}`]);
  const params = new URLSearchParams({ query: String(query || ''), limit: String(opts.limit || 20), index: 'relevance', facets: JSON.stringify(facets) });
  if (opts.offset) params.set('offset', String(opts.offset));
  const r = await httpJson('https://api.modrinth.com/v2/search?' + params.toString());
  return (r.hits || []).map((h) => ({ id: h.project_id, slug: h.slug, title: h.title, description: h.description, downloads: h.downloads, icon: h.icon_url, author: h.author, categories: h.categories || [] }));
}

async function modrinthVersions(projectId, opts = {}) {
  const params = new URLSearchParams();
  if (opts.loader) params.set('loaders', JSON.stringify([opts.loader]));
  if (opts.gameVersion) params.set('game_versions', JSON.stringify([opts.gameVersion]));
  const arr = await httpJson(`https://api.modrinth.com/v2/project/${encodeURIComponent(projectId)}/version?` + params.toString());
  return (arr || []).map((v) => ({
    id: v.id, name: v.name, versionNumber: v.version_number, projectId: v.project_id,
    loaders: v.loaders || [], gameVersions: v.game_versions || [],
    files: (v.files || []).map((f) => ({ filename: f.filename, url: f.url, hashes: f.hashes || {}, primary: !!f.primary, size: f.size })),
  }));
}

/** 把 Modrinth 某版本的某个文件下到游戏目录（默认 mods/，也可 resourcepacks/、shaderpacks/）。 */
async function installModrinthFile(gameDir, file, sub = 'mods', opts = {}) {
  const name = path.basename(file.filename || '');
  if (!name) throw new Error('文件名无效');
  const dest = path.join(gameDir, sub, name);
  const sha1 = file.hashes && file.hashes.sha1;
  const r = await downloadFile(file.url, dest, sha1, { ...opts, timeoutMs: 180000 });
  return { path: dest, bytes: r.bytes, cached: r.cached };
}

// ───────────────────────────── 账号 ─────────────────────────────

const MS_DEVICE_CODE = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode';
const MS_TOKEN = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/token';

async function msDeviceCodeStart(clientId) {
  if (!clientId) throw new Error('未配置微软应用 Client ID（设置 → 账号）');
  const body = new URLSearchParams({ client_id: clientId, scope: 'XboxLive.signin offline_access' });
  return httpJson(MS_DEVICE_CODE, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: body.toString() });
}

/** 轮询一次设备码结果：返回 {pending:true} 或 {accessToken, refreshToken}。 */
async function msPollToken(clientId, deviceCode) {
  const body = new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:device_code', client_id: clientId, device_code: deviceCode });
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 20000);
  try {
    const res = await fetch(MS_TOKEN, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: body.toString(), signal: ctrl.signal });
    const j = await res.json().catch(() => ({}));
    if (res.ok && j.access_token) return { pending: false, accessToken: j.access_token, refreshToken: j.refresh_token || null };
    if (j.error === 'authorization_pending' || j.error === 'slow_down') return { pending: true };
    throw new Error('微软登录失败：' + (j.error_description || j.error || res.status));
  } finally { clearTimeout(timer); }
}

/** 微软 access_token → Xbox Live → XSTS → Minecraft 正版链。返回 {name, uuid, accessToken, xuid}。 */
async function msAuthMinecraft(msAccessToken) {
  const xbl = await httpJson('https://user.auth.xboxlive.com/user/authenticate', {
    method: 'POST', headers: { 'Content-Type': 'application/json', 'x-xbl-contract-version': '1' },
    body: JSON.stringify({ Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket: 'd=' + msAccessToken }, RelyingParty: 'http://auth.xboxlive.com', TokenType: 'JWT' }),
  });
  const xtoken = xbl.Token;
  const xsts = await httpJson('https://xsts.auth.xboxlive.com/xsts/authorize', {
    method: 'POST', headers: { 'Content-Type': 'application/json', 'x-xbl-contract-version': '1' },
    body: JSON.stringify({ Properties: { SandboxId: 'RETAIL', UserTokens: [xtoken] }, RelyingParty: 'rp://api.minecraftservices.com/', TokenType: 'JWT' }),
  });
  const uhs = xsts.DisplayClaims && xsts.DisplayClaims.xui && xsts.DisplayClaims.xui[0] && xsts.DisplayClaims.xui[0].uhs;
  if (!uhs) throw new Error('XSTS 返回缺少 uhs');
  const mc = await httpJson('https://api.minecraftservices.com/authentication/login_with_xbox', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ identityToken: `XBL3.0 x=${uhs};${xsts.Token}` }),
  });
  const prof = await httpJson('https://api.minecraftservices.com/minecraft/profile', { headers: { Authorization: 'Bearer ' + mc.access_token } });
  if (!prof || !prof.id) throw new Error('该微软账号没有购买 Minecraft（或资料未初始化）');
  return { name: prof.name, uuid: prof.id, accessToken: mc.access_token, xuid: (xsts.DisplayClaims.xui[0].xid) || '0' };
}

// ───────────────────────────── 外观与贴图（五类） ─────────────────────────────

const LOOK_TYPES = { skin: { w: 64, h: 64, title: '皮肤' }, cape: { w: 64, h: 32, title: '披风' }, totem: { w: 16, h: 16, title: '图腾' }, elytra: { w: 64, h: 32, title: '鞘翅' }, shulker: { w: 64, h: 64, title: '潜影盒' } };

function lookDir(configDir, type) {
  const t = LOOK_TYPES[type];
  if (!t) throw new Error('未知贴图类型：' + type);
  return path.join(configDir, 'looks', type);
}

function listLooks(configDir, type) {
  const dir = lookDir(configDir, type);
  let names = [];
  try { names = fs.readdirSync(dir).filter((n) => n.toLowerCase().endsWith('.png')); } catch (_) { return []; }
  let active = null;
  try { active = JSON.parse(fs.readFileSync(path.join(dir, 'active.json'), 'utf8')).active || null; } catch (_) { /* ignore */ }
  return names.sort().map((n) => ({ name: n, path: path.join(dir, n), size: fs.statSync(path.join(dir, n)).size, active: n === active }));
}

/** 存一张贴图（PNG 前 8 字节校验，防非图片文件混入）；返回文件路径。 */
function saveLook(configDir, type, name, pngBuf) {
  const t = LOOK_TYPES[type];
  if (!t) throw new Error('未知贴图类型：' + type);
  const buf = Buffer.isBuffer(pngBuf) ? pngBuf : Buffer.from(pngBuf);
  if (buf.length < 8 || buf.readUInt32BE(0) !== 0x89504e47) throw new Error('不是 PNG 图片');
  const w = buf.length > 24 ? buf.readUInt32BE(16) : 0;
  const h = buf.length > 24 ? buf.readUInt32BE(20) : 0;
  const dir = lookDir(configDir, type);
  fs.mkdirSync(dir, { recursive: true });
  const safe = String(name || `${type}_${Date.now()}.png`).replace(/[\\/:*?"<>|]/g, '_').replace(/\.png$/i, '') + '.png';
  const dest = path.join(dir, safe);
  fs.writeFileSync(dest, buf);
  setActiveLook(configDir, type, safe);
  return { path: dest, width: w, height: h, name: safe, warn: w !== t.w || h !== t.h ? `尺寸 ${w}×${h} 与${t.title}标准 ${t.w}×${t.h} 不同` : '' };
}

function setActiveLook(configDir, type, name) {
  const dir = lookDir(configDir, type);
  fs.mkdirSync(dir, { recursive: true });
  const active = name && fs.existsSync(path.join(dir, name)) ? name : null;
  fs.writeFileSync(path.join(dir, 'active.json'), JSON.stringify({ active, type }));
  return active;
}

/** 生成资源包 zip（pack.mcmeta + assets/minecraft/textures/entity 或 item 对应图），可直接放进 resourcepacks/。 */
function buildLookPack(configDir, outZip, names = {}) {
  const meta = { pack: { pack_format: 34, description: 'GCL 外观资源包（skin/cape/totem/elytra/shulker）' } };
  const entries = [{ name: 'pack.mcmeta', data: JSON.stringify(meta, null, 2) }];
  const map = { skin: 'assets/minecraft/textures/entity/player/wide/{n}.png', cape: 'assets/minecraft/textures/entity/cape/{n}.png', totem: 'assets/minecraft/textures/item/totem_of_undying.png', elytra: 'assets/minecraft/textures/entity/elytra.png', shulker: 'assets/minecraft/textures/entity/shulker/shulker.png' };
  for (const type of Object.keys(LOOK_TYPES)) {
    const dir = lookDir(configDir, type);
    const file = names[type] || (() => { try { return JSON.parse(fs.readFileSync(path.join(dir, 'active.json'), 'utf8')).active; } catch (_) { return null; } })();
    if (!file) continue;
    const p = path.join(dir, path.basename(file));
    if (!fs.existsSync(p)) continue;
    const rel = map[type].replace('{n}', path.basename(file, '.png'));
    entries.push({ name: rel, data: fs.readFileSync(p) });
  }
  const buf = E.writeZip(entries);
  fs.mkdirSync(path.dirname(outZip), { recursive: true });
  fs.writeFileSync(outZip, buf);
  return { path: outZip, entries: entries.length, bytes: buf.length };
}

// ───────────────────────────── 补丁中心（Ed25519 验签 → 逐文件 SHA-256 → 原子落位 / 失败回滚）──────────────
const PATCH_MANIFEST_URL = 'https://gclteam.github.io/GCL-MC/patches/patch.json';
let patchManifestCache = null;

async function patchManifest(force = false) {
  if (patchManifestCache && !force) return patchManifestCache;
  const j = await httpJson(PATCH_MANIFEST_URL);
  if (!E.verifyPatchManifest(j)) throw new Error('补丁清单签名校验失败，已拒绝（清单可能被篡改）');
  patchManifestCache = j;
  return j;
}

/** 安装补丁：校验清单里该补丁每个文件的 size/sha256，全部写进临时目录后再 rename 原子落位；任一步失败清掉临时目录、状态不变。 */
async function installPatch(configDir, manifest, id) {
  if (!manifest || !E.verifyPatchManifest(manifest)) throw new Error('补丁清单签名校验失败，已拒绝安装');
  const p = (manifest.patches || []).find((x) => x && x.id === id);
  if (!p) throw new Error('清单里没有补丁：' + id);
  const root = E.patchRoot(configDir);
  const tmp = path.join(root, `.tmp-${id}-${Date.now()}`);
  const finalDir = path.join(root, `${id}@${p.version}`);
  const files = [];
  try {
    fs.mkdirSync(tmp, { recursive: true });
    for (const f of p.files || []) {
      if (!E.safeZipEntry(f.path) || /^[a-zA-Z]:/.test(f.path)) throw new Error('补丁文件路径不合法：' + f.path);
      const res = await fetch(f.url, { headers: { 'User-Agent': UA } });
      if (!res.ok) throw new Error(`下载 ${f.path} 失败：HTTP ${res.status}`);
      const buf = Buffer.from(await res.arrayBuffer());
      if (buf.length !== f.size) throw new Error(`${f.path} 大小不符（期望 ${f.size}，实际 ${buf.length}）`);
      if (crypto.createHash('sha256').update(buf).digest('hex') !== f.sha256) throw new Error(`${f.path} SHA-256 不符，已拒装`);
      const dst = path.join(tmp, f.path);
      fs.mkdirSync(path.dirname(dst), { recursive: true });
      fs.writeFileSync(dst, buf);
      files.push(f.path);
    }
    fs.rmSync(finalDir, { recursive: true, force: true });
    fs.mkdirSync(root, { recursive: true });
    fs.renameSync(tmp, finalDir);
  } catch (e) {
    try { fs.rmSync(tmp, { recursive: true, force: true }); } catch (_) { /* ignore */ }
    throw e;
  }
  const st = E.loadPatchState(configDir);
  st[id] = { version: p.version, name: p.name || id, type: p.type || '', enabled: true, jvm_args: Array.isArray(p.jvm_args) ? p.jvm_args.map(String) : [], files, dir: finalDir, installed_at: new Date().toISOString() };
  E.savePatchState(configDir, st);
  return st[id];
}

function uninstallPatch(configDir, id) {
  const st = E.loadPatchState(configDir);
  if (!st[id]) return { ok: true };
  try { fs.rmSync(path.join(E.patchRoot(configDir), `${id}@${st[id].version}`), { recursive: true, force: true }); } catch (_) { /* ignore */ }
  delete st[id];
  E.savePatchState(configDir, st);
  return { ok: true };
}

function setPatchEnabled(configDir, id, on) {
  const st = E.loadPatchState(configDir);
  if (!st[id]) throw new Error('未安装补丁：' + id);
  st[id].enabled = !!on;
  E.savePatchState(configDir, st);
  return st[id];
}

// ───────────────────────────── 外置登录（authlib-injector）─────────────────────────────
const AUTHLIB_LATEST = 'https://authlib-injector.yushi.moe/artifact/latest.json';

/** 取注入器 jar：已缓存直接用；否则下载 latest.json 指向的版本并校验 sha256，原子写入 configDir/authlib-injector/authlib-injector.jar。 */
async function ensureAuthlibInjector(configDir) {
  const dir = path.join(configDir, 'authlib-injector');
  const jar = path.join(dir, 'authlib-injector.jar');
  try { if (fs.statSync(jar).size > 10000) return jar; } catch (_) { /* 未缓存 */ }
  const meta = await httpJson(AUTHLIB_LATEST);
  const url = String(meta.download_url || '');
  const want = String((meta.checksums && meta.checksums.sha256) || '');
  if (!/^https:\/\//.test(url)) throw new Error('authlib-injector 下载地址异常');
  const res = await fetch(url, { headers: { 'User-Agent': UA } });
  if (!res.ok) throw new Error('下载 authlib-injector 失败：HTTP ' + res.status);
  const buf = Buffer.from(await res.arrayBuffer());
  if (!want || crypto.createHash('sha256').update(buf).digest('hex') !== want) throw new Error('authlib-injector SHA-256 不符，已拒装');
  fs.mkdirSync(dir, { recursive: true });
  const tmp = jar + '.tmp';
  fs.writeFileSync(tmp, buf);
  fs.renameSync(tmp, jar);
  return jar;
}

/** 取外置登录服务器信息（Yggdrasil API 根 JSON）：prefetched 为其 base64，供 -Dauthlibinjector.yggdrasil.prefetched 注入。 */
async function authlibServer(apiRoot) {
  const root = String(apiRoot || '').trim().replace(/\/+$/, '');
  if (!/^https?:\/\//.test(root)) throw new Error('外置登录服务器地址需以 https:// 开头');
  const res = await fetch(root, { headers: { 'User-Agent': UA, Accept: 'application/json' } });
  const text = await res.text();
  let j;
  try { j = JSON.parse(text); } catch (_) { throw new Error('外置登录服务器返回的不是 JSON（请检查地址）'); }
  if (!res.ok) throw new Error('外置登录服务器不可用：HTTP ' + res.status);
  return { meta: (j && j.meta) || {}, prefetched: Buffer.from(text, 'utf8').toString('base64') };
}

/** 外置登录：向服务器 /authserver/authenticate 换 accessToken，返回可直接存进账户列表的对象。 */
async function authlibLogin(apiRoot, username, password) {
  const info = await authlibServer(apiRoot);
  const root = String(apiRoot).trim().replace(/\/+$/, '');
  const res = await fetch(root + '/authserver/authenticate', {
    method: 'POST', headers: { 'User-Agent': UA, 'Content-Type': 'application/json' },
    body: JSON.stringify({ agent: { name: 'Minecraft', version: 1 }, username: String(username || ''), password: String(password || ''), requestUser: false }),
  });
  const text = await res.text();
  let j = {};
  try { j = JSON.parse(text); } catch (_) { /* 非 JSON */ }
  if (!res.ok || !j.accessToken || !j.selectedProfile) throw new Error('外置登录失败：' + (j.errorMessage || j.error || ('HTTP ' + res.status)));
  return { type: 'authlib', name: j.selectedProfile.name, uuid: j.selectedProfile.id, accessToken: j.accessToken, apiRoot: root, serverName: (info.meta && info.meta.serverName) || '', prefetched: info.prefetched };
}

// ───────────────────────────── 配置单源（GclConfig） ─────────────────────────────

const CONFIG_VERSION = '1.8.0';
const DEFAULT_CONFIG = () => ({
  version: CONFIG_VERSION, account_name: '', java_path: '', game_dir: '', renderer: 'auto', theme: 'dark', language: 'zh_CN',
  memory_mb: 2048, jvm_args: '', download_source: 'official', version_isolation: false, accounts: [], aliases: {}, ms_client_id: '', always_latest_save: false, card_launch: false, latest_instance: '', muted_latest: [],
});

function normalizeConfig(raw) {
  const base = DEFAULT_CONFIG();
  const c = raw && typeof raw === 'object' ? raw : {};
  const out = { ...base };
  for (const k of Object.keys(base)) {
    if (k in c) {
      const v = c[k];
      if (typeof base[k] === 'boolean') out[k] = !!v;
      else if (typeof base[k] === 'number') out[k] = Number.isFinite(Number(v)) ? Number(v) : base[k];
      else if (Array.isArray(base[k])) out[k] = Array.isArray(v) ? v : base[k];
      else if (base[k] && typeof base[k] === 'object') out[k] = v && typeof v === 'object' && !Array.isArray(v) ? v : base[k];
      else out[k] = v == null ? base[k] : String(v);
    }
  }
  out.version = CONFIG_VERSION;
  out.memory_mb = Math.min(65536, Math.max(256, Math.round(out.memory_mb)));
  if (!['official', 'bmclapi'].includes(out.download_source)) out.download_source = 'official';
  if (!['dark', 'light'].includes(out.theme)) out.theme = 'dark';
  if (!['zh_CN', 'zh_TW', 'en_US'].includes(out.language)) out.language = 'zh_CN';
  return out;
}

function exportConfig(cfg) {
  return JSON.stringify(normalizeConfig(cfg), null, 2);
}

function importConfig(raw) {
  let j;
  try { j = JSON.parse(String(raw)); } catch (e) { throw new Error('配置不是合法 JSON：' + e.message); }
  if (!j || typeof j !== 'object' || Array.isArray(j)) throw new Error('配置应为 JSON 对象');
  const looksLikeCfg = ['game_dir', 'java_path', 'account_name', 'version', 'memory_mb'].some((k) => k in j);
  if (!looksLikeCfg) throw new Error('这不是 GCL 配置（未找到任何已知字段）');
  return normalizeConfig(j);
}

function configPath(configDir) { return path.join(configDir, 'gcl-config.json'); }

function loadConfig(configDir) {
  try { return normalizeConfig(JSON.parse(fs.readFileSync(configPath(configDir), 'utf8'))); } catch (_) { return DEFAULT_CONFIG(); }
}

function saveConfig(configDir, cfg) {
  fs.mkdirSync(configDir, { recursive: true });
  const norm = normalizeConfig(cfg);
  fs.writeFileSync(configPath(configDir), JSON.stringify(norm, null, 2));
  return norm;
}

module.exports = {
  UA, httpJson, downloadFile, mirrorUrls, pool, sha1File,
  getManifest, listRemoteVersions, installVersion,
  fabricLoaderVersions, installFabric,
  installMrpack,
  modrinthSearch, modrinthVersions, installModrinthFile,
  msDeviceCodeStart, msPollToken, msAuthMinecraft,
  LOOK_TYPES, lookDir, listLooks, saveLook, setActiveLook, buildLookPack,
  PATCH_MANIFEST_URL, patchManifest, installPatch, uninstallPatch, setPatchEnabled,
  AUTHLIB_LATEST, ensureAuthlibInjector, authlibServer, authlibLogin,
  CONFIG_VERSION, DEFAULT_CONFIG, normalizeConfig, exportConfig, importConfig, configPath, loadConfig, saveConfig,
};