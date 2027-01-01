'use strict';
/*
 * GCL Desktop — Electron 主进程（GCL 1.8.2，期 F 重构版）
 * 只做三件事：开窗口、把 IPC 通道转给 engine.js / net.js、把外部链接交给系统浏览器。
 * 所有业务逻辑都在 engine.js（本地纯函数）与 net.js（联网）里，方便脱离 Electron 直接跑测试。
 */

const { app, BrowserWindow, ipcMain, dialog, shell } = require('electron');
const path = require('path');
const fs = require('fs');
const E = require('./engine.js');
const N = require('./net.js');

const isDev = !app.isPackaged;
let win = null;

function configDir() {
  return process.env.GCL_CONFIG_DIR || path.join(app.getPath('userData'), 'gcl');
}

function defaultGameDir() {
  const home = require('os').homedir();
  const candidates = process.platform === 'win32'
    ? [path.join(process.env.APPDATA || path.join(home, 'AppData', 'Roaming'), '.minecraft'), path.join(home, '.minecraft')]
    : [path.join(home, '.minecraft')];
  return candidates.find((p) => fs.existsSync(p)) || candidates[0];
}

function createWindow() {
  win = new BrowserWindow({
    width: 1180, height: 760, minWidth: 940, minHeight: 620,
    backgroundColor: '#0B0B0C',
    title: 'GCL',
    autoHideMenuBar: true,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: false },
  });
  win.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:\/\//i.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
  if (isDev) win.webContents.on('before-input-event', (_e, input) => { if (input.key === 'F12') win.webContents.toggleDevTools(); });
}

// 启动前补齐外置登录注入信息：外置登录账号需要 authlib-injector 的 jar 与服务器预取数据
async function withAuthlib(o) {
  const acc = o.account;
  if (!acc || acc.type !== 'authlib') return o;
  const jarPath = await N.ensureAuthlibInjector(configDir());
  let prefetched = acc.prefetched || '';
  if (!prefetched) prefetched = (await N.authlibServer(acc.apiRoot)).prefetched;
  return { ...o, authlib: { jarPath, apiRoot: acc.apiRoot, prefetched } };
}
// 已启用补丁的 JVM 参数（安全模式 skip=true 时不追加）
function withPatchArgs(o, skip) {
  if (skip) return o;
  const pj = E.enabledPatchJvmArgs(configDir());
  if (!pj.length) return o;
  return { ...o, extraJvmArgs: [...(o.extraJvmArgs || []), ...pj] };
}

// ───────────────────────────── IPC 路由 ─────────────────────────────
// 通道名用「模块.函数」；返回统一 {ok:true,data} / {ok:false,error}，界面只判断 ok。

const handlers = {
  'app.info': async () => ({ version: app.getVersion(), electron: process.versions.electron, node: process.versions.node, os: E.osName(), arch: E.archName(), configDir: configDir(), defaultGameDir: defaultGameDir() }),
  'config.load': async () => N.loadConfig(configDir()),
  'config.save': async (cfg) => N.saveConfig(configDir(), cfg),
  'config.export': async (cfg) => N.exportConfig(cfg),
  'config.import': async (raw) => N.importConfig(raw),
  'dialog.pickDir': async () => { const r = await dialog.showOpenDialog(win, { properties: ['openDirectory'] }); return r.canceled ? null : r.filePaths[0]; },
  'dialog.pickFile': async (filters) => { const r = await dialog.showOpenDialog(win, { properties: ['openFile'], filters: filters || [] }); return r.canceled ? null : r.filePaths[0]; },
  'shell.openExternal': async (url) => { if (!/^https?:\/\//i.test(String(url))) throw new Error('只允许打开 http/https 链接'); await shell.openExternal(url); return true; },
  'shell.openPath': async (p) => shell.openPath(p),

  'fs.list': async (dir) => E.fsList(dir),
  'fs.readText': async (p, max) => E.fsReadText(p, max),
  'fs.writeText': async (p, content) => E.fsWriteText(p, content),
  'fs.mkdir': async (p) => E.fsMkdir(p),
  'fs.rename': async (from, to) => E.fsRename(from, to),
  'fs.copy': async (from, to) => E.fsCopy(from, to),
  'fs.delete': async (p, recursive) => E.fsDelete(p, recursive || false, [configDir()]),

  'engine.detectJavas': async (extra) => E.detectJavas(extra || undefined),
  'engine.offlineUuid': async (name) => E.offlineUuid(String(name || '')),
  'engine.listVersions': async (gameDir) => E.listVersions(gameDir),
  'engine.versionInfo': async (gameDir, id) => E.versionInfo(gameDir, id),
  'engine.buildPlan': async (opts) => E.buildLaunchPlan(await withAuthlib(withPatchArgs({ ...(opts || {}) }, false))),
  'engine.launch': async (opts) => {
    const st = E.recordLaunchStart(configDir(), opts.versionId);
    const started = Date.now();
    // 期 F 遗留②④：外置登录注入 authlib-injector；已启用补丁的 JVM 参数启动时追加（安全模式下不追加）
    const safeOpts = await withAuthlib(withPatchArgs({ ...opts }, st.safeMode));
    if (st.safeMode) safeOpts.extraJvmArgs = [...(safeOpts.extraJvmArgs || []), '-Dgcl.safeMode=true'];
    const res = E.launchVersion(safeOpts, {
      onExit: (code, signal) => {
        E.recordLaunchExit(configDir(), { code: code || 0, uptimeMs: Date.now() - started });
        if (win && !win.isDestroyed()) win.webContents.send('launch.exit', { pid: res.pid, code, signal, uptimeMs: Date.now() - started });
      },
      onError: (e) => { if (win && !win.isDestroyed()) win.webContents.send('launch.exit', { pid: 0, code: -1, error: e.message }); },
    });
    return res;
  },
  'engine.launchState': async () => { try { return JSON.parse(fs.readFileSync(E.launchStateFile(configDir()), 'utf8')); } catch (_) { return { failures: 0, safeMode: false }; } },
  'engine.crashReports': async (gameDir, id) => E.listCrashReports(gameDir, id),
  'engine.caches': async () => E.caches.stats,
  'engine.pendingMigration': async (fromDir, latestMc) => E.pendingMigrationItems(fromDir, latestMc),
  'engine.migrateSaves': async (fromDir, dstDir, backupDir) => E.migrateSaves(fromDir, dstDir, backupDir),

  'net.remoteVersions': async () => N.listRemoteVersions(),
  'net.installVersion': async (gameDir, id, opts) => N.installVersion(gameDir, id, { ...opts, onProgress: (p) => { if (win && !win.isDestroyed()) win.webContents.send('download.progress', p); } }),
  'net.fabricLoaders': async (mc) => N.fabricLoaderVersions(mc),
  'net.installFabric': async (gameDir, mc, loader) => N.installFabric(gameDir, mc, loader),
  'net.installMrpack': async (gameDir, file) => N.installMrpack(gameDir, file, { onProgress: (p) => { if (win && !win.isDestroyed()) win.webContents.send('download.progress', p); } }),
  'net.modrinthSearch': async (q, opts) => N.modrinthSearch(q, opts),
  'net.modrinthVersions': async (id, opts) => N.modrinthVersions(id, opts),
  'net.modrinthInstall': async (gameDir, file, sub) => N.installModrinthFile(gameDir, file, sub),
  'net.msStart': async (clientId) => N.msDeviceCodeStart(clientId),
  'net.msPoll': async (clientId, code) => N.msPollToken(clientId, code),
  'net.msAuthMc': async (msToken) => N.msAuthMinecraft(msToken),
  'net.authlibServer': async (root) => N.authlibServer(root),
  'net.authlibLogin': async (root, user, pass) => N.authlibLogin(root, user, pass),

  'net.patchManifest': async (force) => N.patchManifest(!!force),
  'patch.state': async () => E.loadPatchState(configDir()),
  'patch.install': async (manifest, id) => N.installPatch(configDir(), manifest, id),
  'patch.uninstall': async (id) => N.uninstallPatch(configDir(), id),
  'patch.toggle': async (id, on) => N.setPatchEnabled(configDir(), id, !!on),

  'look.types': async () => N.LOOK_TYPES,
  'look.list': async (type) => N.listLooks(configDir(), type),
  'look.save': async (type, name, b64) => N.saveLook(configDir(), type, name, Buffer.from(String(b64), 'base64')),
  'look.read': async (type, name) => fs.readFileSync(path.join(N.lookDir(configDir(), type), path.basename(String(name)))).toString('base64'),
  'look.importPng': async (type) => {
    const r = await dialog.showOpenDialog(win, { properties: ['openFile'], filters: [{ name: 'PNG 图片', extensions: ['png'] }] });
    if (r.canceled || !r.filePaths[0]) return null;
    const f = r.filePaths[0];
    return N.saveLook(configDir(), type, path.basename(f), fs.readFileSync(f));
  },
  'look.activate': async (type, name) => N.setActiveLook(configDir(), type, name),
  'look.buildPack': async (outZip, names) => N.buildLookPack(configDir(), outZip, names || {}),
  'look.dir': async (type) => N.lookDir(configDir(), type),

  // 建筑列表（与安卓端同一套本地目录约定）：扫描 / 导入 / 删除本机建筑与结构文件
  'buildings.dir': async () => buildingsDir(),
  'buildings.list': async () => listBuildings(),
  'buildings.import': async () => {
    const r = await dialog.showOpenDialog(win, { properties: ['openFile', 'multiSelections'], filters: [{ name: '建筑 / 结构文件', extensions: BUILDING_EXTS.map((e) => e.slice(1)) }] });
    if (r.canceled || !r.filePaths.length) return { imported: 0, skipped: 0 };
    const dir = buildingsDir(); fs.mkdirSync(dir, { recursive: true });
    let imported = 0; let skipped = 0;
    for (const f of r.filePaths) {
      const base = path.basename(f);
      if (!BUILDING_EXTS.includes(path.extname(base).toLowerCase())) { skipped++; continue; }
      fs.copyFileSync(f, path.join(dir, base)); imported++;
    }
    return { imported, skipped };
  },
  'buildings.delete': async (rel) => {
    const root = path.resolve(buildingsDir());
    const target = path.resolve(root, String(rel || ''));
    if (!target.startsWith(root + path.sep)) throw new Error('路径不在建筑目录内');
    if (fs.existsSync(target)) fs.unlinkSync(target);
    return true;
  },
};

const BUILDING_EXTS = ['.schem', '.schematic', '.litematic', '.nbt', '.mcstructure', '.zip'];
function buildingsDir() { return path.join(configDir(), 'buildings'); }
function listBuildings() {
  const root = buildingsDir();
  if (!fs.existsSync(root)) return [];
  const out = [];
  const walk = (dir, depth) => {
    for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, ent.name);
      if (ent.isDirectory()) { if (depth < 1) walk(full, depth + 1); continue; }
      const ext = path.extname(ent.name).toLowerCase();
      if (!BUILDING_EXTS.includes(ext)) continue;
      const rel = path.relative(root, full);
      const st = fs.statSync(full);
      out.push({ rel, name: ent.name, ext, category: depth > 0 ? path.basename(dir) : '未分类', size: st.size, mtime: st.mtimeMs });
    }
  };
  walk(root, 0);
  out.sort((a, b) => a.category.localeCompare(b.category) || a.name.localeCompare(b.name));
  return out;
}

for (const [ch, fn] of Object.entries(handlers)) {
  ipcMain.handle(ch, async (_ev, ...args) => {
    try { return { ok: true, data: await fn(...args) }; } catch (e) { return { ok: false, error: (e && e.message) || String(e) }; }
  });
}

// 期 F 复查修（批 6）：单实例锁——二次双击图标只把已有窗口提到前台，不开第二个进程抢写 gcl-config.json
const gotLock = app.requestSingleInstanceLock();
if (!gotLock) {
  app.quit();
} else {
  app.on('second-instance', () => { if (win && !win.isDestroyed()) { if (win.isMinimized()) win.restore(); win.focus(); } });
  app.whenReady().then(() => {
    createWindow();
    app.on('activate', () => { if (BrowserWindow.getAllWindows().length === 0) createWindow(); });
  });
  app.on('window-all-closed', () => { if (process.platform !== 'darwin') app.quit(); });
}
