'use strict';
/*
 * GCL Desktop 引擎（Electron 版，纯 Node 标准库，零第三方依赖）
 * ---------------------------------------------------------------------------
 * 这一份文件是「引擎」的唯一定义：文件工具、启动计划、Java 检测、原生库解压（带缓存）、
 * 版本/实例信息、zip 读写、离线 UUID（与安卓 MD5 v3 一致）、崩溃/启动状态。
 * IPC（electron/main.js）只做薄封装；界面（renderer/）只经 preload 暴露的 API 访问引擎。
 *
 * 分层约定（期 F 重构，规则 14「提炼核心逻辑」）：
 *   顶层导出 = 纯函数（不读全局状态、不弹窗、不联网）→ 可以被属性测试直接打；
 *   带缓存的函数（listVersions / buildLaunchPlan）在 clearCaches() 后回到纯函数行为；
 *   所有路径参数都是「绝对路径字符串」，统一用 path.join 拼接，不手拼 / 或 \。
 */

const fs = require('fs');
const path = require('path');
const os = require('os');
const crypto = require('crypto');
const zlib = require('zlib');
const { spawn } = require('child_process');

// ───────────────────────────── 基础工具 ─────────────────────────────

function osName() {
  if (process.platform === 'win32') return 'windows';
  if (process.platform === 'darwin') return 'osx';
  return 'linux';
}

function archName(arch = process.arch) {
  if (arch === 'ia32' || arch === 'x86') return 'x86';
  if (arch === 'x64' || arch === 'x86_64') return 'x86_64';
  if (arch === 'arm64' || arch === 'aarch64') return 'arm64';
  return arch;
}

function toPosix(p) {
  return String(p).replace(/\\/g, '/');
}

// ───────────────────────────── 文件级工具 ─────────────────────────────

function fsList(dir) {
  if (!fs.existsSync(dir) || !fs.statSync(dir).isDirectory()) throw new Error('目录不存在：' + dir);
  const out = [];
  for (const name of fs.readdirSync(dir)) {
    let st;
    try { st = fs.statSync(path.join(dir, name)); } catch (_) { continue; }
    out.push({ name, path: path.join(dir, name), isDir: st.isDirectory(), size: st.isDirectory() ? 0 : st.size });
  }
  out.sort((a, b) => (a.isDir === b.isDir ? 0 : a.isDir ? -1 : 1) || a.name.toLowerCase().localeCompare(b.name.toLowerCase()));
  return out;
}

function fsReadText(file, maxBytes = 512 * 1024) {
  const st = fs.statSync(file);
  if (!st.isFile()) throw new Error('不是文件：' + file);
  if (st.size > maxBytes) throw new Error(`文件超过 ${maxBytes} 字节上限（${st.size} 字节）`);
  const buf = fs.readFileSync(file);
  const txt = buf.toString('utf8');
  if (txt.includes('\uFFFD') && !buf.includes(Buffer.from('\uFFFD', 'utf8'))) throw new Error('文件不是 UTF-8 文本');
  return txt;
}

function fsWriteText(file, content) {
  const parent = path.dirname(file);
  if (parent && !fs.existsSync(parent)) fs.mkdirSync(parent, { recursive: true });
  const buf = Buffer.from(content, 'utf8');
  fs.writeFileSync(file, buf);
  return buf.length;
}

function fsMkdir(dir) {
  fs.mkdirSync(dir, { recursive: true });
}

function fsRename(from, to) {
  if (fs.existsSync(to)) throw new Error('目标已存在：' + to);
  fs.renameSync(from, to);
}

function fsCopy(from, to) {
  if (!fs.existsSync(from)) throw new Error('源不存在：' + from);
  return copyRecursive(from, to);
}

function copyRecursive(src, dst) {
  const st = fs.statSync(src);
  if (st.isDirectory()) {
    fs.mkdirSync(dst, { recursive: true });
    let n = 0;
    for (const name of fs.readdirSync(src)) n += copyRecursive(path.join(src, name), path.join(dst, name));
    return n;
  }
  const parent = path.dirname(dst);
  if (parent && !fs.existsSync(parent)) fs.mkdirSync(parent, { recursive: true });
  fs.copyFileSync(src, dst);
  return 1;
}

/** 删除保护：拒绝空路径、盘符根（C:\ 或 C:）、文件系统根（/）以及仅有一级的路径（如 C:\Windows、/etc）。 */
function isProtectedPath(p) {
  const t = String(p || '').trim();
  if (!t) return true;
  if (/^[A-Za-z]:/.test(t)) {
    const rest = t.slice(2).replace(/^[\\/]+/, '');
    const n = rest.split(/[\\/]/).filter((x) => x.length > 0).length;
    if (n <= 1) return true;
  }
  const norm = toPosix(t);
  if (norm.startsWith('/')) {
    const n = norm.split('/').filter((x) => x.length > 0).length;
    if (n <= 1) return true;
  }
  return false;
}

/** 额外保护（U 盘/桌面端）：家目录、系统目录、游戏目录根本身一律不准删。 */
function isExtraProtected(p, extraRoots = []) {
  const abs = path.resolve(p);
  const norm = toPosix(abs);
  const home = toPosix(path.resolve(os.homedir()));
  if (norm === home) return true;
  for (const root of ['C:/Windows', 'C:/Program Files', 'C:/Program Files (x86)', '/etc', '/usr', '/bin', '/var']) {
    const r = toPosix(root).toLowerCase();
    const a = norm.toLowerCase();
    // 期 F 复查修：系统目录本身与它们的子路径都受保护（原来只挡根，C:\Windows\System32 可被删）
    if (a === r || a.startsWith(r + '/')) return true;
  }
  for (const ex of extraRoots) {
    if (ex && path.resolve(ex) === abs) return true;
  }
  return false;
}

function fsDelete(p, recursive = false, extraRoots = []) {
  if (!fs.existsSync(p)) throw new Error('路径不存在：' + p);
  let abs;
  try { abs = fs.realpathSync(p); } catch (_) { abs = path.resolve(p); }
  if (isProtectedPath(abs) || isProtectedPath(p) || isExtraProtected(abs, extraRoots) || isExtraProtected(p, extraRoots)) {
    throw new Error('拒绝删除根目录、盘符根、家目录或受保护目录');
  }
  const st = fs.statSync(abs);
  if (st.isDirectory()) {
    if (!recursive) {
      try { fs.rmdirSync(abs); } catch (e) { throw new Error('目录非空，请使用递归删除：' + e.message); }
    } else {
      fs.rmSync(abs, { recursive: true, force: false });
    }
  } else {
    fs.unlinkSync(abs);
  }
}

// ───────────────────────────── zip 读写（标准库 zlib，无第三方包） ─────────────────────────────

const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c >>> 0;
  }
  return t;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

/** 读整个 zip（内存版，体积上限 512MB）：返回 [{name, data:Buffer}]；支持 store(0)/deflate(8)。 */
function readZip(buf) {
  if (!Buffer.isBuffer(buf)) buf = Buffer.from(buf);
  let eocd = -1;
  for (let i = buf.length - 22; i >= Math.max(0, buf.length - 65557); i--) {
    if (buf.readUInt32LE(i) === 0x06054b50) { eocd = i; break; }
  }
  if (eocd < 0) throw new Error('解析 zip 失败：找不到中央目录结束记录');
  const count = buf.readUInt16LE(eocd + 10);
  let p = buf.readUInt32LE(eocd + 16);
  const out = [];
  for (let n = 0; n < count; n++) {
    if (buf.readUInt32LE(p) !== 0x02014b50) throw new Error('解析 zip 失败：中央目录损坏');
    const method = buf.readUInt16LE(p + 10);
    const compSize = buf.readUInt32LE(p + 20);
    const nameLen = buf.readUInt16LE(p + 28);
    const extraLen = buf.readUInt16LE(p + 30);
    const commentLen = buf.readUInt16LE(p + 32);
    const localOff = buf.readUInt32LE(p + 42);
    const name = buf.toString('utf8', p + 46, p + 46 + nameLen);
    p += 46 + nameLen + extraLen + commentLen;
    const lNameLen = buf.readUInt16LE(localOff + 26);
    const lExtra = buf.readUInt16LE(localOff + 28);
    const start = localOff + 30 + lNameLen + lExtra;
    const raw = buf.subarray(start, start + compSize);
    let data;
    if (method === 0) data = Buffer.from(raw);
    else if (method === 8) data = zlib.inflateRawSync(raw);
    else throw new Error('不支持的 zip 压缩方式：' + method);
    out.push({ name, data });
  }
  return out;
}

/** 写一个 zip（deflate）；输入 [{name, data}]，返回 Buffer。 */
function writeZip(entries) {
  const local = [];
  const central = [];
  let offset = 0;
  for (const e of entries) {
    const nameBuf = Buffer.from(e.name, 'utf8');
    const data = Buffer.isBuffer(e.data) ? e.data : Buffer.from(String(e.data), 'utf8');
    const comp = zlib.deflateRawSync(data);
    const crc = crc32(data);
    const lh = Buffer.alloc(30);
    lh.writeUInt32LE(0x04034b50, 0);
    lh.writeUInt16LE(20, 4);
    lh.writeUInt16LE(0x0800, 6); // UTF-8 文件名
    lh.writeUInt16LE(8, 8);
    lh.writeUInt32LE(crc, 14);
    lh.writeUInt32LE(comp.length, 18);
    lh.writeUInt32LE(data.length, 22);
    lh.writeUInt16LE(nameBuf.length, 26);
    local.push(lh, nameBuf, comp);
    const ch = Buffer.alloc(46);
    ch.writeUInt32LE(0x02014b50, 0);
    ch.writeUInt16LE(20, 4);
    ch.writeUInt16LE(20, 6);
    ch.writeUInt16LE(0x0800, 8);
    ch.writeUInt16LE(8, 10);
    ch.writeUInt32LE(crc, 16);
    ch.writeUInt32LE(comp.length, 20);
    ch.writeUInt32LE(data.length, 24);
    ch.writeUInt16LE(nameBuf.length, 28);
    ch.writeUInt32LE(offset, 42);
    central.push(ch, nameBuf);
    offset += lh.length + nameBuf.length + comp.length;
  }
  const cd = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(entries.length, 8);
  end.writeUInt16LE(entries.length, 10);
  end.writeUInt32LE(cd.length, 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...local, cd, end]);
}

function safeZipEntry(name) {
  const n = toPosix(name);
  if (n.startsWith('/') || /^[A-Za-z]:/.test(n)) return false;
  const parts = n.split('/');
  return !parts.some((x) => x === '..');
}

// ───────────────────────────── Minecraft 版本 / 启动引擎 ─────────────────────────────

/** 评估 Minecraft version.json 的 rules：无 rules 视为允许；按顺序匹配 os.name / os.arch / features。 */
function rulesAllow(rules, os_ = osName(), arch = archName()) {
  if (!Array.isArray(rules) || rules.length === 0) return true;
  let allowed = false;
  for (const r of rules) {
    if (!r || typeof r !== 'object') continue;
    const action = r.action || '';
    let matched = true;
    if (r.os && typeof r.os === 'object') {
      if (typeof r.os.name === 'string' && r.os.name !== os_) matched = false;
      if (typeof r.os.arch === 'string') {
        const a = r.os.arch === 'x86' ? 'x86' : r.os.arch === 'arm64' ? 'arm64' : r.os.arch;
        if (a !== arch) matched = false;
      }
      // os.version 正则（部分库有）：离线按当前系统版本匹配
      if (matched && typeof r.os.version === 'string') {
        try { if (!new RegExp(r.os.version).test(os.release())) matched = false; } catch (_) { /* ignore */ }
      }
    }
    if (r.features && typeof r.features === 'object') {
      // has_custom_resolution / is_demo_user 等：离线启动一律按 false 处理
      for (const v of Object.values(r.features)) {
        if (v === true) { matched = false; break; }
      }
    }
    if (matched) allowed = action === 'allow';
  }
  return allowed;
}

/** 把 Maven 坐标 group:artifact:version[:classifier][@ext] 转为相对路径。非法返回 null。 */
function mavenToPath(coord) {
  if (typeof coord !== 'string' || !coord) return null;
  let c = coord;
  let ext = 'jar';
  const at = c.indexOf('@');
  if (at >= 0) { ext = c.slice(at + 1) || 'jar'; c = c.slice(0, at); }
  const parts = c.split(':');
  if (parts.length < 3 || !parts[0] || !parts[1] || !parts[2]) return null;
  const [group, artifact, version, classifier] = parts;
  const file = classifier ? `${artifact}-${version}-${classifier}.${ext}` : `${artifact}-${version}.${ext}`;
  return `${group.replace(/\./g, '/')}/${artifact}/${version}/${file}`;
}

function readVersionJson(gameDir, id) {
  const p = path.join(gameDir, 'versions', id, `${id}.json`);
  let raw;
  try { raw = fs.readFileSync(p, 'utf8'); } catch (e) { throw new Error(`读取版本文件失败 ${p}：${e.message}`); }
  try { return JSON.parse(raw); } catch (e) { throw new Error('版本 JSON 解析失败：' + e.message); }
}

function resolveVersion(gameDir, id) {
  return resolveInner(gameDir, id, 0, new Set());
}

function resolveInner(gameDir, id, depth, chain) {
  if (depth > 8) throw new Error('inheritsFrom 嵌套过深');
  if (chain.has(id)) throw new Error('inheritsFrom 出现环：' + id);
  chain.add(id);
  const v = readVersionJson(gameDir, id);
  const parentId = typeof v.inheritsFrom === 'string' ? v.inheritsFrom : null;
  let parent = null;
  if (parentId && parentId !== id) parent = resolveInner(gameDir, parentId, depth + 1, chain);
  const ownLibs = Array.isArray(v.libraries) ? v.libraries : [];
  const libraries = parent ? [...parent.libraries, ...ownLibs] : ownLibs.slice();
  const strOr = (k, fb) => (typeof v[k] === 'string' ? v[k] : fb);
  const mainClass = strOr('mainClass', parent ? parent.mainClass : '');
  const versionType = strOr('type', parent ? parent.versionType : '');
  let assetsIndex = parent ? parent.assetsIndex : '';
  if (v.assetIndex && typeof v.assetIndex.id === 'string') assetsIndex = v.assetIndex.id;
  else if (typeof v.assets === 'string') assetsIndex = v.assets;
  const takeArgs = (key, parentVals) => {
    const own = v.arguments && Array.isArray(v.arguments[key]) ? v.arguments[key] : [];
    if (own.length > 0) return own.slice();
    return parentVals ? parentVals.slice() : [];
  };
  const jvmArgs = takeArgs('jvm', parent ? parent.jvmArgs : null);
  const gameArgs = takeArgs('game', parent ? parent.gameArgs : null);
  const legacyArgs = typeof v.minecraftArguments === 'string' ? v.minecraftArguments : parent ? parent.legacyArgs : null;
  return { id, mainClass, versionType, assetsIndex, libraries, jvmArgs, gameArgs, legacyArgs };
}

function sub(template, vars) {
  let s = String(template);
  for (const k of Object.keys(vars)) s = s.split('${' + k + '}').join(String(vars[k]));
  return s;
}

function expandArgList(items, os_, arch, vars) {
  const out = [];
  if (!Array.isArray(items)) return out;
  for (const item of items) {
    if (typeof item === 'string') { out.push(sub(item, vars)); continue; }
    if (!item || typeof item !== 'object') continue;
    if (!rulesAllow(item.rules, os_, arch)) continue;
    if (typeof item.value === 'string') out.push(sub(item.value, vars));
    else if (Array.isArray(item.value)) for (const a of item.value) if (typeof a === 'string') out.push(sub(a, vars));
  }
  return out;
}

/** 离线 UUID：与安卓 UUID.nameUUIDFromBytes(("OfflinePlayer:"+name).getBytes(UTF_8)) 同算法（MD5 → v3 UUID）。 */
function offlineUuid(name) {
  const h = crypto.createHash('md5').update('OfflinePlayer:' + name, 'utf8').digest();
  h[6] = (h[6] & 0x0f) | 0x30; // version 3
  h[8] = (h[8] & 0x3f) | 0x80; // variant RFC4122
  const hex = h.toString('hex');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

// ───────────────────────────── 原生库解压（带缓存，U2／规则 13） ─────────────────────────────

/**
 * 解压原生库 jar 到 dest。缓存规则：dest/.gcl-natives.json 记录 jar 大小＋mtime＋文件清单；
 * 若记录匹配且清单文件都在，则跳过解压（原来每次启动都全量重解压）。
 * 返回 {count, cached}。
 */
function extractNatives(jar, dest) {
  const st = fs.statSync(jar);
  const marker = path.join(dest, '.gcl-natives.json');
  let manifest = null;
  try { manifest = JSON.parse(fs.readFileSync(marker, 'utf8')); } catch (_) { manifest = null; }
  if (manifest && manifest.jarSize === st.size && manifest.jarMtimeMs === Math.trunc(st.mtimeMs) && Array.isArray(manifest.files)) {
    const ok = manifest.files.every((f) => fs.existsSync(path.join(dest, f)));
    if (ok) return { count: manifest.files.length, cached: true };
  }
  fs.mkdirSync(dest, { recursive: true });
  const entries = readZip(fs.readFileSync(jar));
  const files = [];
  for (const e of entries) {
    if (e.name.endsWith('/')) continue;
    if (!safeZipEntry(e.name)) continue;
    if (e.name.startsWith('META-INF/')) continue;
    const outName = path.posix.basename(e.name);
    if (!outName) continue;
    fs.writeFileSync(path.join(dest, outName), e.data);
    files.push(outName);
  }
  fs.writeFileSync(marker, JSON.stringify({ jarSize: st.size, jarMtimeMs: Math.trunc(st.mtimeMs), files }));
  return { count: files.length, cached: false };
}

// ───────────────────────────── 计划缓存 / 版本扫描（规则 13） ─────────────────────────────

const caches = { versions: new Map(), plans: new Map(), stats: { planHits: 0, planMisses: 0, versionHits: 0, versionMisses: 0, nativesHits: 0, nativesMisses: 0 } };

function clearCaches() {
  caches.versions.clear();
  caches.plans.clear();
}

function fileSig(p) {
  try { const s = fs.statSync(p); return `${s.size}:${Math.trunc(s.mtimeMs)}`; } catch (_) { return 'missing'; }
}

/** 版本 JSON 链签名（自己＋inheritsFrom 全部祖先的 size:mtime），用来给计划缓存失效。 */
function chainSignature(gameDir, id) {
  const sigs = [];
  let cur = id;
  for (let i = 0; i < 10; i++) {
    const p = path.join(gameDir, 'versions', cur, `${cur}.json`);
    sigs.push(cur + '=' + fileSig(p));
    let v;
    try { v = JSON.parse(fs.readFileSync(p, 'utf8')); } catch (_) { break; }
    if (typeof v.inheritsFrom !== 'string' || v.inheritsFrom === cur) break;
    cur = v.inheritsFrom;
  }
  return sigs.join('|');
}

/** 扫描版本目录：缓存键 = versions 目录本身 mtimeMs + 各子 json 的存在签名（目录没变直接返回缓存）。 */
function listVersions(gameDir) {
  const dir = path.join(gameDir, 'versions');
  let dirSig = 'none';
  try { dirSig = String(Math.trunc(fs.statSync(dir).mtimeMs)); } catch (_) { return []; }
  // 子目录内 json 新建/删除会改 versions 目录 mtime（POSIX/Windows 均如此）；JSON 内容变化靠 buildLaunchPlan 的链签名兜。
  const key = dir + '|' + dirSig;
  const hit = caches.versions.get(key);
  // 目录 mtime 没变且 2 秒内 → 直接返回缓存（不再逐 id stat：600 个版本的 existsSync 就是全部耗时，缓存等于白做）
  if (hit && hit.dirSig === dirSig && Date.now() - hit.time < 2000) {
    caches.stats.versionHits++;
    return hit.ids.slice();
  }
  if (hit && hit.dirSig === dirSig) {
    // 超过 2 秒做一次全量复核（防目录 mtime 精度不足漏掉「子目录里 json 被删」）
    if (hit.ids.every((id) => fs.existsSync(path.join(dir, id, `${id}.json`)))) {
      hit.time = Date.now();
      caches.stats.versionHits++;
      return hit.ids.slice();
    }
  }
  caches.stats.versionMisses++;
  const ids = [];
  let rd = [];
  try { rd = fs.readdirSync(dir); } catch (_) { return []; }
  for (const name of rd) {
    try { if (fs.statSync(path.join(dir, name, `${name}.json`)).isFile()) ids.push(name); } catch (_) { /* skip */ }
  }
  ids.sort();
  caches.versions.clear();
  caches.versions.set(key, { dirSig, ids: ids.slice(), time: Date.now() });
  return ids;
}

// ───────────────────────────── 启动计划 ─────────────────────────────

function normalizeOptions(opts) {
  const o = opts || {};
  return {
    gameDir: String(o.gameDir || o.game_dir || ''),
    versionId: String(o.versionId || o.version_id || ''),
    javaPath: String(o.javaPath || o.java_path || ''),
    playerName: String(o.playerName || o.player_name || ''),
    maxMemoryMb: Number(o.maxMemoryMb != null ? o.maxMemoryMb : o.max_memory_mb || 0) || undefined,
    extraJvmArgs: Array.isArray(o.extraJvmArgs || o.extra_jvm_args) ? (o.extraJvmArgs || o.extra_jvm_args).map(String) : [],
    extraGameArgs: Array.isArray(o.extraGameArgs || o.extra_game_args) ? (o.extraGameArgs || o.extra_game_args).map(String) : [],
    account: o.account || null,
    authlib: o.authlib && typeof o.authlib === 'object' ? { jarPath: String(o.authlib.jarPath || ''), apiRoot: String(o.authlib.apiRoot || ''), prefetched: String(o.authlib.prefetched || '') } : null,
    dryRun: !!(o.dryRun || o.dry_run),
    isolation: !!(o.isolation),
    os: o.os || osName(),
    arch: o.arch || archName(),
  };
}

function buildLaunchPlan(rawOpts) {
  const opts = normalizeOptions(rawOpts);
  if (!fs.existsSync(opts.gameDir) || !fs.statSync(opts.gameDir).isDirectory()) throw new Error('游戏目录不存在：' + opts.gameDir);
  if (!opts.javaPath.trim()) throw new Error('未指定 Java 路径');
  const os_ = opts.os;
  const arch = opts.arch;
  const rv = resolveVersion(opts.gameDir, opts.versionId);
  if (!rv.mainClass) throw new Error('版本 JSON 缺少 mainClass');
  const versionsDir = path.join(opts.gameDir, 'versions');
  // 版本隔离：实例自己的目录；不隔离：游戏根目录（.minecraft）
  const runDir = opts.isolation ? path.join(versionsDir, opts.versionId) : opts.gameDir;
  const nativesDir = path.join(versionsDir, opts.versionId, `natives-${os_}`);
  const baseKey = [opts.gameDir, opts.versionId, opts.javaPath, opts.playerName, opts.maxMemoryMb || '', opts.extraJvmArgs.join('\u0001'), opts.extraGameArgs.join('\u0001'), JSON.stringify(opts.account || null), JSON.stringify(opts.authlib || null), opts.isolation ? 1 : 0, os_, arch, chainSignature(opts.gameDir, opts.versionId)].join('\u0002');
  const hit = caches.plans.get(baseKey);
  if (hit && hit.every((e) => fs.existsSync(e.p))) {
    caches.stats.planHits++;
    return clonePlan(hit[0].plan);
  }
  caches.stats.planMisses++;
  fs.mkdirSync(nativesDir, { recursive: true });

  const cp = [];
  const seen = new Set();
  for (const lib of rv.libraries) {
    if (!lib || typeof lib !== 'object') continue;
    if (!rulesAllow(lib.rules, os_, arch)) continue;
    const name = typeof lib.name === 'string' ? lib.name : '';
    const artPath = (lib.downloads && lib.downloads.artifact && lib.downloads.artifact.path) || mavenToPath(name);
    if (artPath && !seen.has(artPath)) {
      const full = path.join(opts.gameDir, 'libraries', artPath);
      if (!fs.existsSync(full)) throw new Error('缺少依赖库：' + full);
      seen.add(artPath);
      cp.push(full);
    }
    const nat = lib.natives && typeof lib.natives[os_] === 'string' ? lib.natives[os_] : null;
    if (nat) {
      const classifier = nat.replace(/\$\{arch\}/g, arch === 'x86' ? '32' : '64');
      let natPath = lib.downloads && lib.downloads.classifiers && lib.downloads.classifiers[classifier] && lib.downloads.classifiers[classifier].path;
      if (!natPath) {
        const parts = name.split(':');
        if (parts.length >= 3) natPath = mavenToPath(`${parts[0]}:${parts[1]}:${parts[2]}:${classifier}`);
      }
      if (natPath) {
        const jar = path.join(opts.gameDir, 'libraries', natPath);
        if (!fs.existsSync(jar)) throw new Error('缺少原生库：' + jar);
        const r = extractNatives(jar, nativesDir);
        caches.stats[r.cached ? 'nativesHits' : 'nativesMisses']++;
      }
    }
  }
  const clientJar = path.join(versionsDir, opts.versionId, `${opts.versionId}.jar`);
  if (fs.existsSync(clientJar)) cp.push(clientJar);
  if (cp.length === 0) throw new Error('classpath 为空：找不到版本 jar 与依赖库');
  const sep = os_ === 'windows' ? ';' : ':';
  const classpath = cp.join(sep);
  // 期 F 复查修：assets 始终在游戏根（安装器写的是 <gameDir>/assets）；版本隔离只影响运行目录 saves/mods 等。
  const assetsDir = path.join(opts.gameDir, 'assets');
  const acct = opts.account || {};
  const player = (opts.playerName || acct.name || '').trim() || 'Player';
  const uuid = acct.uuid || offlineUuid(player);
  const accessToken = acct.accessToken || '0';
  const userType = acct.type === 'microsoft' ? 'msa' : acct.type === 'authlib' ? 'mojang' : 'legacy';
  const mem = Math.max(256, opts.maxMemoryMb || 2048);
  const vars = {
    auth_player_name: player,
    version_name: rv.id,
    game_directory: runDir,
    assets_root: assetsDir,
    assets_index_name: rv.assetsIndex,
    auth_uuid: uuid,
    auth_access_token: accessToken,
    auth_session: acct.type === 'microsoft' ? `token:${accessToken}:${uuid}` : accessToken,
    user_type: userType,
    version_type: rv.versionType,
    natives_directory: nativesDir,
    launcher_name: 'GCL',
    launcher_version: '1.8.1',
    classpath,
    classpath_separator: sep,
    user_properties: '{}',
    game_assets: assetsDir,
    library_directory: path.join(opts.gameDir, 'libraries'),
    auth_xuid: acct.xuid || '0',
    clientid: acct.clientId || '0',
    user_id: uuid,
  };
  const args = [`-Xmx${mem}m`, `-Djava.library.path=${nativesDir}`];
  const jvm = expandArgList(rv.jvmArgs, os_, arch, vars);
  if (!jvm.some((a) => a === '-cp' || a === '-classpath')) jvm.push('-cp', classpath);
  // 期 F 遗留②：外置登录（authlib-injector）自动注入：-javaagent 指向注入器，预取元数据走 yggdrasil.prefetched
  if (acct.type === 'authlib') {
    if (!opts.authlib || !opts.authlib.jarPath) throw new Error('外置登录账号需要注入器：缺少 authlib.jarPath');
    if (!opts.authlib.apiRoot) throw new Error('外置登录账号缺少服务器地址 apiRoot');
    args.push(`-javaagent:${opts.authlib.jarPath}=${opts.authlib.apiRoot}`);
    if (opts.authlib.prefetched) args.push(`-Dauthlibinjector.yggdrasil.prefetched=${opts.authlib.prefetched}`);
  }
  args.push(...jvm, ...opts.extraJvmArgs, rv.mainClass);
  let game;
  if (rv.gameArgs.length > 0) game = expandArgList(rv.gameArgs, os_, arch, vars);
  else if (rv.legacyArgs) game = rv.legacyArgs.split(/\s+/).filter(Boolean).map((t) => sub(t, vars));
  else game = [];
  game.push(...opts.extraGameArgs);
  args.push(...game);
  const plan = { java: opts.javaPath, mainClass: rv.mainClass, args, classpathCount: cp.length, nativesDir, assetsDir, runDir, player, uuid, versionId: rv.id, os: os_, arch, memoryMb: mem };
  while (caches.plans.size >= 64) caches.plans.delete(caches.plans.keys().next().value); // 期 F 复查：计划缓存封顶 64 条，防长时间使用无限增长
  caches.plans.set(baseKey, [{ kind: 'dir', p: nativesDir }, { kind: 'dir', p: opts.gameDir }].map((e) => ({ ...e, plan })));
  return clonePlan(plan);
}

function clonePlan(p) {
  return { ...p, args: p.args.slice() };
}

function launchVersion(rawOpts, hooks = {}) {
  const plan = buildLaunchPlan(rawOpts);
  if (normalizeOptions(rawOpts).dryRun) {
    return { pid: 0, mainClass: plan.mainClass, classpathCount: plan.classpathCount, commandPreview: `${plan.java} ${plan.args.join(' ')}`, plan };
  }
  const child = spawn(plan.java, plan.args, { cwd: plan.runDir, stdio: ['ignore', hooks.pipe ? 'pipe' : 'ignore', hooks.pipe ? 'pipe' : 'ignore'], windowsHide: true });
  if (hooks.onLog) {
    if (child.stdout) child.stdout.on('data', (d) => hooks.onLog(d.toString('utf8')));
    if (child.stderr) child.stderr.on('data', (d) => hooks.onLog(d.toString('utf8')));
  }
  if (hooks.onExit) child.on('exit', (code, signal) => hooks.onExit(code, signal));
  child.on('error', (e) => { if (hooks.onError) hooks.onError(e); });
  return { pid: child.pid || 0, mainClass: plan.mainClass, classpathCount: plan.classpathCount, commandPreview: `${plan.java} ${plan.args.slice(0, 6).join(' ')}`, plan };
}

// ───────────────────────────── Java 检测 ─────────────────────────────

function javaMajorFromRelease(text) {
  for (const line of String(text).split(/\r?\n/)) {
    const t = line.trim();
    if (t.startsWith('JAVA_VERSION=')) {
      const v = t.slice('JAVA_VERSION='.length).trim().replace(/^"|"$/g, '');
      const parts = v.split(/[._\-+]/);
      if (parts[0] === '1') return parseInt(parts[1] || '0', 10) || 0;
      return parseInt(parts[0] || '0', 10) || 0;
    }
  }
  return 0;
}

function detectJavas(extra, env = process.env) {
  const win = osName() === 'windows';
  const exe = win ? 'javaw.exe' : 'java';
  const candidates = [];
  if (extra && String(extra).trim()) candidates.push(String(extra).trim());
  if (env.JAVA_HOME) candidates.push(path.join(env.JAVA_HOME, 'bin', exe));
  if (win) {
    for (const base of ['C:\\Program Files\\Java', 'C:\\Program Files\\Eclipse Adoptium', 'C:\\Program Files\\Microsoft', 'C:\\Program Files\\Zulu']) {
      try { for (const n of fs.readdirSync(base)) candidates.push(path.join(base, n, 'bin', 'javaw.exe')); } catch (_) { /* ignore */ }
    }
  }
  const mcRoots = [];
  if (env.APPDATA) mcRoots.push(path.join(env.APPDATA, '.minecraft'));
  if (env.USERPROFILE) mcRoots.push(path.join(env.USERPROFILE, '.minecraft'));
  if (env.HOME) mcRoots.push(path.join(env.HOME, '.minecraft'));
  const rt = [];
  for (const root of mcRoots) {
    let names = [];
    try { names = fs.readdirSync(path.join(root, 'runtime')); } catch (_) { continue; }
    for (const n of names) {
      let rel = '';
      try { rel = fs.readFileSync(path.join(root, 'runtime', n, 'release'), 'utf8'); } catch (_) { /* ignore */ }
      const major = javaMajorFromRelease(rel);
      for (const e of [exe, 'java.exe', 'java']) {
        const p = path.join(root, 'runtime', n, 'bin', e);
        try { if (fs.statSync(p).isFile()) { rt.push({ major, path: p }); break; } } catch (_) { /* ignore */ }
      }
    }
  }
  rt.sort((a, b) => b.major - a.major || (b.path.toLowerCase().endsWith('javaw.exe') ? 1 : 0) - (a.path.toLowerCase().endsWith('javaw.exe') ? 1 : 0) || a.path.localeCompare(b.path));
  for (const r of rt) candidates.push(r.path);
  if (env.PATH) for (const dir of env.PATH.split(path.delimiter)) { if (dir) candidates.push(path.join(dir, exe)); }
  const seen = new Set();
  const out = [];
  for (const c of candidates) {
    if (!c || seen.has(c)) continue;
    try { if (!fs.statSync(c).isFile()) continue; } catch (_) { continue; }
    seen.add(c);
    let major = 0;
    try { major = javaMajorFromRelease(fs.readFileSync(path.join(path.dirname(path.dirname(c)), 'release'), 'utf8')); } catch (_) { /* ignore */ }
    out.push({ path: c, version: major ? String(major) : null });
    if (out.length >= 12) break;
  }
  return out;
}

// ───────────────────────────── 实例信息（A2） ─────────────────────────────

function dirStats(dir) {
  let size = 0;
  let files = 0;
  let latest = 0;
  const walk = (d) => {
    let ents = [];
    try { ents = fs.readdirSync(d, { withFileTypes: true }); } catch (_) { return; }
    for (const e of ents) {
      const p = path.join(d, e.name);
      if (e.isDirectory()) walk(p);
      else {
        try { const s = fs.statSync(p); size += s.size; files++; if (s.mtimeMs > latest) latest = s.mtimeMs; } catch (_) { /* ignore */ }
      }
    }
  };
  walk(dir);
  return { size, files, latest };
}

function countEntries(dir, filter) {
  let ents = [];
  try { ents = fs.readdirSync(dir); } catch (_) { return 0; }
  return ents.filter(filter || (() => true)).length;
}

/** 实例详情：与手机端详情页同名的计数（存档/资源包/光影/模组/截图/日志）＋占用＋上次游玩。 */
function versionInfo(gameDir, versionId) {
  const inst = path.join(gameDir, 'versions', versionId);
  // 运行目录判定（批 3 画像 C1 修）：实例目录里只要有 saves/mods/resourcepacks/shaderpacks/logs 任一 → 实例目录（版本隔离）；
  // 否则游戏根目录有 saves → 根目录（不隔离的老实例）；都没有（刚装的空实例）→ 仍用实例目录，这样新丢进 mods 的模组也数得到。
  const instHasContent = ['saves', 'mods', 'resourcepacks', 'shaderpacks', 'logs'].some((d) => { try { return fs.existsSync(path.join(inst, d)); } catch (_) { return false; } });
  const rootHasSaves = (() => { try { return fs.existsSync(path.join(gameDir, 'saves')); } catch (_) { return false; } })();
  const runDir = instHasContent || !rootHasSaves ? inst : gameDir;
  const st = (() => { try { return dirStats(inst); } catch (_) { return { size: 0, files: 0, latest: 0 }; } })();
  const saves = path.join(runDir, 'saves');
  let lastPlayed = 0;
  try {
    for (const n of fs.readdirSync(saves)) {
      try { const m = fs.statSync(path.join(saves, n)).mtimeMs; if (m > lastPlayed) lastPlayed = m; } catch (_) { /* ignore */ }
    }
  } catch (_) { /* no saves */ }
  const logs = path.join(inst, 'logs', 'latest.log');
  try { const m = fs.statSync(logs).mtimeMs; if (m > lastPlayed) lastPlayed = m; } catch (_) { /* ignore */ }
  return {
    id: versionId,
    dir: inst,
    exists: fs.existsSync(path.join(inst, `${versionId}.json`)),
    size: st.size,
    files: st.files,
    saves: countEntries(saves, (n) => !n.startsWith('.')),
    resourcepacks: countEntries(path.join(runDir, 'resourcepacks')),
    shaderpacks: countEntries(path.join(runDir, 'shaderpacks')),
    mods: countEntries(path.join(runDir, 'mods'), (n) => n.endsWith('.jar')),
    modsDisabled: countEntries(path.join(runDir, 'mods'), (n) => n.endsWith('.jar.disabled')),
    screenshots: countEntries(path.join(runDir, 'screenshots')),
    crashReports: countEntries(path.join(runDir, 'crash-reports')),
    lastPlayed,
    runDir,
  };
}

/** 启动状态/崩溃自愈（D4）：每次启动前写 launching.json；正常退出清除；异常退出累加失败计数。 */
function launchStateFile(configDir) { return path.join(configDir, 'launch-state.json'); }

function recordLaunchStart(configDir, versionId) {
  const f = launchStateFile(configDir);
  let st = { failures: 0, safeMode: false, lastVersion: null, launches: 0 };
  try { st = { ...st, ...JSON.parse(fs.readFileSync(f, 'utf8')) }; } catch (_) { /* first run */ }
  const crashPending = st.pending === true;
  if (crashPending) st.failures = (st.failures || 0) + 1;
  st.pending = true;
  st.launches = (st.launches || 0) + 1;
  st.lastVersion = versionId;
  st.safeMode = (st.failures || 0) >= 1;
  st.safeModeApplied = false;
  fs.mkdirSync(configDir, { recursive: true });
  fs.writeFileSync(f, JSON.stringify(st));
  return st;
}

/** 游戏正常退出（退出码 0 且超过 30 秒）：清 pending、清 failures、解除安全模式。 */
function recordLaunchExit(configDir, { code, uptimeMs }) {
  const f = launchStateFile(configDir);
  let st = { failures: 0, safeMode: false, pending: false };
  try { st = { ...st, ...JSON.parse(fs.readFileSync(f, 'utf8')) }; } catch (_) { /* ignore */ }
  st.pending = false;
  if (code === 0 && uptimeMs >= 30000) { st.failures = 0; st.safeMode = false; }
  else if (code !== 0) st.failures = Math.min(9, (st.failures || 0) + 1);
  st.safeMode = (st.failures || 0) >= 1;
  fs.writeFileSync(f, JSON.stringify(st));
  return st;
}

function listCrashReports(gameDir, versionId) {
  const dirs = [path.join(gameDir, 'crash-reports'), ...(versionId ? [path.join(gameDir, 'versions', versionId, 'crash-reports')] : [])];
  const out = [];
  for (const d of dirs) {
    let names = [];
    try { names = fs.readdirSync(d); } catch (_) { continue; }
    for (const n of names) {
      if (!n.endsWith('.txt')) continue;
      try { const s = fs.statSync(path.join(d, n)); out.push({ name: n, path: path.join(d, n), size: s.size, time: s.mtimeMs }); } catch (_) { /* ignore */ }
    }
  }
  out.sort((a, b) => b.time - a.time);
  return out;
}

// ───────────────────────────── 补丁中心：清单验签 + 安装状态（Ed25519） ─────────────────────────────
// 清单签名规范与 GCL/_tools/sign_patch.py 一致：对「去掉 signature 后的规范 JSON」（键排序、无空白、UTF-8）签名。
const PATCH_PUBKEY_B64 = 'jgd1JZFae1hYSf7uSxLjXtRkBY5uAIlAwYeb6VmzQYk=';

function canonicalJson(v) {
  if (v === null || typeof v !== 'object') return JSON.stringify(v);
  if (Array.isArray(v)) return '[' + v.map(canonicalJson).join(',') + ']';
  const ks = Object.keys(v).filter((k) => v[k] !== undefined).sort();
  return '{' + ks.map((k) => JSON.stringify(k) + ':' + canonicalJson(v[k])).join(',') + '}';
}

function ed25519PubKey(rawB64) {
  const raw = Buffer.from(String(rawB64 || ''), 'base64');
  if (raw.length !== 32) throw new Error('Ed25519 公钥应为 32 字节');
  const der = Buffer.concat([Buffer.from('302a300506032b6570032100', 'hex'), raw]);
  return crypto.createPublicKey({ key: der, format: 'der', type: 'spki' });
}

/** 校验补丁清单签名；签名缺失、格式不对、内容被改都返回 false（不抛异常）。 */
function verifyPatchManifest(manifest, pubB64 = PATCH_PUBKEY_B64) {
  try {
    if (!manifest || typeof manifest !== 'object' || Array.isArray(manifest)) return false;
    const s = String(manifest.signature || '');
    if (!s.startsWith('ed25519:')) return false;
    const sig = Buffer.from(s.slice(8), 'base64');
    if (sig.length !== 64) return false;
    const copy = { ...manifest }; delete copy.signature;
    return crypto.verify(null, Buffer.from(canonicalJson(copy), 'utf8'), ed25519PubKey(pubB64), sig);
  } catch (_) { return false; }
}

function patchRoot(configDir) { return path.join(configDir, 'patches'); }
function patchStateFile(configDir) { return path.join(patchRoot(configDir), 'state.json'); }
function loadPatchState(configDir) {
  try { const s = JSON.parse(fs.readFileSync(patchStateFile(configDir), 'utf8')); return s && typeof s === 'object' && !Array.isArray(s) ? s : {}; } catch (_) { return {}; }
}
function savePatchState(configDir, st) {
  fs.mkdirSync(patchRoot(configDir), { recursive: true });
  fs.writeFileSync(patchStateFile(configDir), JSON.stringify(st, null, 2));
  return st;
}
/** 已启用补丁要追加的 JVM 参数；安全模式由调用方决定是否跳过。 */
function enabledPatchJvmArgs(configDir) {
  const st = loadPatchState(configDir);
  const out = [];
  for (const id of Object.keys(st)) if (st[id] && st[id].enabled && Array.isArray(st[id].jvm_args)) out.push(...st[id].jvm_args.map(String));
  return out;
}

// ───────────────────────────── 永远最新版本存档：迁移 ─────────────────────────────
const SAVE_KINDS = ['saves', 'mods', 'modpacks', 'shaderpacks', 'resourcepacks'];

/** 版本号比较（按数字段比，缺段按 0）：a>b 返回正，相等 0，a<b 返回负。 */
function compareMcVersion(a, b) {
  const pa = String(a || '').split(/[^0-9]+/).filter(Boolean).map(Number);
  const pb = String(b || '').split(/[^0-9]+/).filter(Boolean).map(Number);
  const n = Math.max(pa.length, pb.length);
  for (let i = 0; i < n; i++) { const d = (pa[i] || 0) - (pb[i] || 0); if (d) return d; }
  return 0;
}

/** 实例 id 里的 MC 版本（如 fabric-loader-0.18.4-26.2 → 26.2；26.2 → 26.2）。 */
function mcVersionOfInstance(id) {
  const s = String(id || '');
  const m = s.match(/-(\d+\.\d+(?:\.\d+)?)$/);
  return m ? m[1] : s;
}

/** 「名字不含最新版本号」的未就绪项（与手机端 GclLatestSave.missingItems 同口径，最多每类 50 项）。 */
function pendingMigrationItems(fromDir, latestMc, kinds = SAVE_KINDS) {
  const out = [];
  const needle = String(latestMc || '').toLowerCase();
  for (const kind of kinds) {
    let names = [];
    try { names = fs.readdirSync(path.join(fromDir, kind)).filter((n) => !n.startsWith('.')).slice(0, 50); } catch (_) { continue; }
    for (const n of names) if (!n.toLowerCase().includes(needle)) out.push(`${kind}/${n}`);
  }
  return out;
}

function zipDirInto(dir, prefix, entries) {
  for (const n of fs.readdirSync(dir)) {
    const full = path.join(dir, n);
    const st = fs.statSync(full);
    const name = prefix + '/' + n;
    if (st.isDirectory()) zipDirInto(full, name, entries);
    else entries.push({ name, data: fs.readFileSync(full) });
  }
}

/** 迁移存档/模组/整合包/光影/资源包：先 zip 备份整个来源，再复制到目标；失败按备份回滚。 */
function migrateSaves(fromDir, dstDir, backupDir, kinds = SAVE_KINDS) {
  const entries = [];
  const have = [];
  for (const kind of kinds) {
    const d = path.join(fromDir, kind);
    if (!fs.existsSync(d)) continue;
    if (fs.statSync(d).isDirectory()) zipDirInto(d, kind, entries); else entries.push({ name: kind, data: fs.readFileSync(d) });
    have.push(kind);
  }
  if (!have.length) return { ok: true, backup: '', copied: [] };
  const backup = path.join(backupDir, `migrate-${Date.now()}.zip`);
  try {
    fs.mkdirSync(backupDir, { recursive: true });
    fs.writeFileSync(backup, writeZip(entries));
  } catch (e) {
    return { ok: false, backup: '', copied: [], error: '备份失败，未开始迁移：' + e.message };
  }
  fs.mkdirSync(dstDir, { recursive: true });
  const ts = Date.now();
  const moved = [];
  const copied = [];
  let cur = null;
  try {
    for (const kind of have) {
      cur = kind;
      const dst = path.join(dstDir, kind);
      if (fs.existsSync(dst)) { const bak = `${dst}.gclbak-${ts}`; fs.renameSync(dst, bak); moved.push([kind, bak]); }
      copyRecursive(path.join(fromDir, kind), dst);
      copied.push(kind);
      cur = null;
    }
  } catch (e) {
    if (cur && !copied.includes(cur)) copied.push(cur); // 复制到一半的项也要清掉
    for (const kind of copied) { try { fs.rmSync(path.join(dstDir, kind), { recursive: true, force: true }); } catch (_) { /* 回滚尽力而为 */ } }
    for (const [kind, bak] of moved) { try { fs.renameSync(bak, path.join(dstDir, kind)); } catch (_) { /* 回滚尽力而为 */ } }
    return { ok: false, backup, copied: [], error: e.message };
  }
  for (const [, bak] of moved) { try { fs.rmSync(bak, { recursive: true, force: true }); } catch (_) { /* ignore */ } }
  return { ok: true, backup, copied };
}

// ───────────────────────────── 导出 ─────────────────────────────

module.exports = {
  osName, archName, toPosix,
  PATCH_PUBKEY_B64, canonicalJson, verifyPatchManifest, patchRoot, patchStateFile, loadPatchState, savePatchState, enabledPatchJvmArgs,
  SAVE_KINDS, compareMcVersion, mcVersionOfInstance, pendingMigrationItems, migrateSaves,
  fsList, fsReadText, fsWriteText, fsMkdir, fsRename, fsCopy, fsDelete, isProtectedPath, isExtraProtected,
  crc32, readZip, writeZip, safeZipEntry,
  rulesAllow, mavenToPath, readVersionJson, resolveVersion, sub, expandArgList, offlineUuid,
  extractNatives, listVersions, buildLaunchPlan, launchVersion, clearCaches, caches, chainSignature,
  detectJavas, javaMajorFromRelease,
  dirStats, countEntries, versionInfo,
  recordLaunchStart, recordLaunchExit, listCrashReports, launchStateFile,
};