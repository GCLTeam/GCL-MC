'use strict';
/*
 * GCL Desktop 1.8.3 界面（Electron 渲染进程，纯 DOM，无框架）。
 * 四个 Tab：游戏 / 版本 / 站点 / 我的（与手机端 gclui v17 同构，Q16）。
 * 所有后端调用走 window.gcl.invoke('模块.函数', ...参数)，返回 {ok,data|error}。
 */

const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const fmtSize = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB']; let i = 0; let n = b; while (n >= 1024 && i < 3) { n /= 1024; i++; } return n.toFixed(i ? 1 : 0) + ' ' + u[i]; };
const fmtTime = (ms) => { if (!ms) return '—'; const d = new Date(ms); const z = (n) => String(n).padStart(2, '0'); return `${d.getFullYear()}-${z(d.getMonth() + 1)}-${z(d.getDate())} ${z(d.getHours())}:${z(d.getMinutes())}`; };
const T = (k) => window.gclT(k);

const state = { cfg: null, info: null, tab: 'game', versions: [], javas: [], logs: [], launching: false, lastPlan: null, refreshTimer: null };

async function inv(ch, ...args) {
  if (!window.gcl) throw new Error('不在 Electron 环境（请用 npm start 启动）');
  const r = await window.gcl.invoke(ch, ...args);
  if (!r || !r.ok) throw new Error((r && r.error) || '未知错误');
  return r.data;
}

let toastTimer = null;
window.gclToast = function (msg) {
  const el = $('#toast'); el.textContent = msg; el.hidden = false;
  clearTimeout(toastTimer); toastTimer = setTimeout(() => { el.hidden = true; }, 2600);
};
function toast(msg) { window.gclToast(msg); }

function openModal(title, bodyHtml, onBind) {
  $('#modal-title').textContent = title;
  $('#modal-body').innerHTML = bodyHtml;
  $('#modal').hidden = false;
  if (onBind) onBind($('#modal-body'));
}
function closeModal() { $('#modal').hidden = true; $('#modal-body').innerHTML = ''; }

async function saveCfg(patch) {
  state.cfg = await inv('config.save', { ...state.cfg, ...patch });
  window.__gclLang = state.cfg.language;
  applyStaticTexts();
}

function applyStaticTexts() {
  $$('#tabbar .tab').forEach((b) => { b.textContent = T('tab.' + b.dataset.tab); b.setAttribute('aria-selected', String(b.dataset.tab === state.tab)); });
  $('#page-title').textContent = T('title.' + state.tab);
}

// ───────────────────────────── 路由 / 刷新 ─────────────────────────────

const views = { game: renderGame, versions: renderVersions, sites: renderSites, me: renderMe };

async function switchTab(tab) {
  state.tab = tab;
  applyStaticTexts();
  await views[tab]();
}

async function refreshVersions() {
  try { state.versions = state.cfg.game_dir ? await inv('engine.listVersions', state.cfg.game_dir) : []; } catch (_) { state.versions = []; }
}

// ───────────────────────────── 游戏 Tab ─────────────────────────────

async function renderGame() {
  const v = $('#view');
  await refreshVersions();
  const launchState = await inv('engine.launchState').catch(() => ({ failures: 0, safeMode: false }));
  const cur = state.versions[0] || '';
  v.innerHTML = `<div class="wrap">
    <div class="card card-hi">
      <div class="row">
        <div class="grow">
          <div class="dim">${T('label.version')}</div>
          <select id="g-ver">${state.versions.length ? state.versions.map((id) => `<option value="${esc(id)}">${esc(id)}${state.cfg.aliases && state.cfg.aliases[id] ? '（' + esc(state.cfg.aliases[id]) + '）' : ''}</option>`).join('') : `<option value="">—</option>`}</select>
        </div>
        <button class="btn lg primary" id="g-launch">${T('btn.launch')}</button>
      </div>
      ${launchState.safeMode ? `<div class="dim" style="margin-top:8px;color:#E5A23D">${T('msg.safeMode')}（累计失败 ${launchState.failures}）</div>` : ''}
      <ul class="steps" id="g-steps">
        <li data-step="1"><span>1 解析版本与继承链</span><span>—</span></li>
        <li data-step="2"><span>2 检查 Java 与游戏目录</span><span>—</span></li>
        <li data-step="3"><span>3 准备原生库</span><span>—</span></li>
        <li data-step="4"><span>4 组装启动参数</span><span>—</span></li>
        <li data-step="5"><span>5 拉起游戏进程</span><span>—</span></li>
      </ul>
      <div class="progress" id="g-prog" hidden><i></i></div>
      <div class="dim mono" id="g-launched" style="margin-top:8px"></div>
    </div>
    <div class="card">
      <div class="row"><b class="grow">模组（mods）</b><button class="btn sm" id="g-mods">刷新</button></div>
      <div id="g-mods-list" class="dim" style="margin-top:8px">加载中…</div>
    </div>
    <div class="card">
      <div class="row"><b class="grow">Modrinth 模组下载</b><span class="dim">公开接口 · 免账号</span></div>
      <div class="row" style="margin-top:8px">
        <input type="text" id="g-mq" class="grow" placeholder="搜模组，如 sodium / lithium / 光影">
        <select id="g-mloader" style="width:120px"><option value="">加载器不限</option><option value="fabric">fabric</option><option value="forge">forge</option><option value="neoforge">neoforge</option><option value="quilt">quilt</option></select>
        <button class="btn primary" id="g-msearch">搜索</button>
      </div>
      <div id="g-mres" style="margin-top:10px"></div>
    </div>
    <div class="card">
      <div class="row"><b class="grow">运行日志</b><button class="btn sm ghost" id="g-clear-log">清空</button></div>
      <pre class="mono" id="g-log" style="margin:8px 0 0;max-height:180px;overflow:auto;color:#A8A8B0;white-space:pre-wrap">${esc(state.logs.slice(-60).join('\n')) || '（暂无）'}</pre>
    </div>
  </div>`;
  if (cur) { $('#g-ver').value = state.lastVersion && state.versions.includes(state.lastVersion) ? state.lastVersion : cur; }
  $('#g-ver').addEventListener('change', (e) => { state.lastVersion = e.target.value; loadMods(); });
  $('#g-launch').addEventListener('click', () => doLaunch());
  $('#g-mods').addEventListener('click', loadMods);
  $('#g-msearch').addEventListener('click', doModrinthSearch);
  $('#g-clear-log').addEventListener('click', () => { state.logs = []; $('#g-log').textContent = '（暂无）'; });
  loadMods();
}

function setStep(n, s, note) {
  const li = $(`#g-steps li[data-step="${n}"]`);
  if (!li) return;
  li.dataset.s = s;
  li.children[1].textContent = note || ({ run: '…', ok: '完成', err: '失败' })[s] || '—';
}

async function loadMods() {
  const box = $('#g-mods-list'); if (!box) return;
  const ver = $('#g-ver') ? $('#g-ver').value : '';
  if (!ver) { box.textContent = '（没有版本）'; return; }
  try {
    const info = await inv('engine.versionInfo', state.cfg.game_dir, ver);
    const entries = await inv('fs.list', `${info.runDir}/mods`).catch(() => []);
    const mods = entries.filter((e) => !e.isDir && (e.name.endsWith('.jar') || e.name.endsWith('.jar.disabled'))); // 期 F 复查：补括号，防同名目录混入
    box.innerHTML = mods.length ? mods.map((m) => `<div class="row" style="padding:3px 0"><span class="grow ellipsis">${esc(m.name)}</span><span class="dim">${fmtSize(m.size)}</span></div>`).join('') : '（还没有模组）';
  } catch (e) { box.textContent = '读取失败：' + e.message; }
}

async function doModrinthSearch() {
  const q = $('#g-mq').value.trim(); if (!q) { toast('请输入搜索词'); return; }
  const box = $('#g-mres'); box.innerHTML = '<div class="dim">搜索中…</div>';
  try {
    const loader = $('#g-mloader').value || undefined;
    const hits = await inv('net.modrinthSearch', q, { loader, limit: 12, type: 'mod' });
    if (!hits.length) { box.innerHTML = '<div class="empty">没搜到结果</div>'; return; }
    box.innerHTML = hits.map((h) => `<div class="list-item"><div class="grow"><div class="title">${esc(h.title)}</div><div class="sub ellipsis">${esc(h.description || '')}</div><div class="dim">下载 ${h.downloads} · ${esc(h.slug)}</div></div><button class="btn sm primary" data-install="${esc(h.id)}" data-slug="${esc(h.slug)}">安装</button></div>`).join('');
    $$('[data-install]', box).forEach((b) => b.addEventListener('click', async () => {
      b.disabled = true; b.textContent = '查询版本…';
      try {
        const ver = $('#g-ver').value;
        let loader2 = $('#g-mloader').value; let gv = ver;
        if (/^\d+\.\d+/.test(ver)) { const m = ver.match(/\d+\.\d+(\.\d+)?/); gv = m ? m[0] : undefined; }
        const verses = await inv('net.modrinthVersions', b.dataset.install, { loader: loader2 || undefined, gameVersion: gv });
        const pick = verses.find((v) => v.files.some((f) => f.primary)) || verses[0];
        if (!pick) throw new Error('没有适配该版本/加载器的文件');
        const file = pick.files.find((f) => f.primary) || pick.files[0];
        // 期 F 复查修：版本隔离时 mods 在各实例目录里，必须装到所选版本的运行目录（与 loadMods 读取位置一致）
        let targetDir = state.cfg.game_dir;
        try { const vi = await inv('engine.versionInfo', state.cfg.game_dir, ver); if (vi && vi.runDir) targetDir = vi.runDir; } catch (_) { /* 取不到就退回游戏根 */ }
        const r = await inv('net.modrinthInstall', targetDir, { ...file, hashes: file.hashes || {} }, 'mods');
        toast('已安装 ' + r.path.split(/[\\/]/).pop() + '（' + fmtSize(r.bytes) + '）');
        loadMods();
      } catch (e) { toast('安装失败：' + e.message); } finally { b.disabled = false; b.textContent = '安装'; }
    }));
  } catch (e) { box.innerHTML = `<div class="empty">搜索失败：${esc(e.message)}</div>`; }
}

async function doLaunch() {
  if (state.launching) { toast('正在启动，请稍候'); return; }
  const ver = $('#g-ver') ? $('#g-ver').value : '';
  if (!ver) { toast(T('msg.chooseVersion')); return; }
  if (!state.cfg.java_path) { toast(T('msg.chooseJava')); return; }
  state.launching = true; state.lastVersion = ver;
  state.logs = [];
  for (let i = 1; i <= 5; i++) setStep(i, '', '—');
  $('#g-prog').hidden = false; $('#g-prog > i').style.width = '8%';
  try {
    setStep(1, 'run'); setStep(2, 'run');
    setStep(3, 'run');
    const plan = await inv('engine.buildPlan', { gameDir: state.cfg.game_dir, versionId: ver, javaPath: state.cfg.java_path, playerName: state.cfg.account_name, maxMemoryMb: state.cfg.memory_mb, extraJvmArgs: (state.cfg.jvm_args || '').split(/\s+/).filter(Boolean), isolation: state.cfg.version_isolation, account: state.cfg.accounts.find((a) => a.name === state.cfg.account_name) || null });
    state.lastPlan = plan;
    setStep(1, 'ok', plan.versionId); setStep(2, 'ok', plan.uuid.slice(0, 8) + '…'); setStep(3, 'ok', `${plan.classpathCount} 项`);
    setStep(4, 'ok', plan.args.length + ' 个参数');
    $('#g-prog > i').style.width = '80%';
    setStep(5, 'run');
    const res = await inv('engine.launch', { gameDir: state.cfg.game_dir, versionId: ver, javaPath: state.cfg.java_path, playerName: state.cfg.account_name, maxMemoryMb: state.cfg.memory_mb, extraJvmArgs: (state.cfg.jvm_args || '').split(/\s+/).filter(Boolean), isolation: state.cfg.version_isolation, account: state.cfg.accounts.find((a) => a.name === state.cfg.account_name) || null });
    setStep(5, 'ok', 'PID ' + res.pid);
    $('#g-launched').textContent = `${T('msg.launched')} ${res.pid} · -Xmx${state.cfg.memory_mb}m\n${res.commandPreview}`;
    $('#g-prog > i').style.width = '100%';
    state.launching = false;
  } catch (e) {
    const running = [1, 2, 3, 4, 5].find((i) => $(`#g-steps li[data-step="${i}"]`).dataset.s === 'run');
    if (running) setStep(running, 'err', e.message.slice(0, 40));
    toast(T('msg.launchFailed') + '：' + e.message);
    state.launching = false;
  }
}

// ───────────────────────────── 版本 Tab ─────────────────────────────

let subTab = 'local';
async function renderVersions() {
  const v = $('#view');
  await refreshVersions();
  v.innerHTML = `<div class="wrap">
    <div class="row" style="margin-bottom:12px">
      ${[['local', '本地版本'], ['online', '在线安装'], ['fabric', 'Fabric 加载器'], ['mrpack', '整合包']].map(([k, n]) => `<button class="chip" data-sub="${k}" aria-pressed="${subTab === k}">${n}</button>`).join('')}
    </div>
    <div id="v-body"></div>
  </div>`;
  $$('[data-sub]').forEach((b) => b.addEventListener('click', () => { subTab = b.dataset.sub; renderVersions(); }));
  if (subTab === 'local') await renderLocalVersions();
  if (subTab === 'online') await renderOnlineVersions();
  if (subTab === 'fabric') renderFabric();
  if (subTab === 'mrpack') renderMrpack();
}

async function renderLocalVersions() {
  const box = $('#v-body');
  if (!state.versions.length) { box.innerHTML = `<div class="empty">${esc(T('msg.noVersions'))}</div>`; return; }
  box.innerHTML = state.versions.map((id) => `<div class="list-item" data-id="${esc(id)}"><div class="grow"><div class="title">${esc(id)}${state.cfg.aliases && state.cfg.aliases[id] ? ' <span class="dim">（' + esc(state.cfg.aliases[id]) + '）</span>' : ''}</div><div class="sub">点击「详情」看存档/模组/占用</div></div><button class="btn sm" data-act="detail">${T('btn.details')}</button><button class="btn sm ghost" data-act="open">${T('btn.openDir')}</button><button class="btn sm danger" data-act="del">${T('btn.delete')}</button></div>`).join('');
  $$('#v-body .list-item').forEach((row) => {
    const id = row.dataset.id;
    row.querySelector('[data-act="detail"]').addEventListener('click', async () => {
      try {
        const i = await inv('engine.versionInfo', state.cfg.game_dir, id);
        openModal('实例详情 · ' + id, `<dl class="kv">
          <dt>目录</dt><dd class="mono">${esc(i.dir)}</dd>
          <dt>占用</dt><dd>${fmtSize(i.size)}（${i.files} 个文件）</dd>
          <dt>存档</dt><dd>${i.saves}</dd><dt>资源包</dt><dd>${i.resourcepacks}</dd><dt>光影</dt><dd>${i.shaderpacks}</dd>
          <dt>模组</dt><dd>${i.mods} 启用 / ${i.modsDisabled} 禁用</dd><dt>截图</dt><dd>${i.screenshots}</dd><dt>崩溃报告</dt><dd>${i.crashReports}</dd>
          <dt>上次游玩</dt><dd>${fmtTime(i.lastPlayed)}</dd></dl>
          <div class="row" style="margin-top:14px"><label class="muted">别名</label><input type="text" id="d-alias" class="grow" value="${esc((state.cfg.aliases || {})[id] || '')}" placeholder="如：我的生存存档"><button class="btn sm primary" id="d-alias-save">保存别名</button></div>
          <div class="row" style="margin-top:14px"><button class="btn sm" id="d-open">${T('btn.openDir')}</button><button class="btn sm primary" id="d-launch">${T('btn.launch')}</button></div>`, (body) => {
          body.querySelector('#d-alias-save').addEventListener('click', async () => { const a = body.querySelector('#d-alias').value.trim(); const aliases = { ...(state.cfg.aliases || {}) }; if (a) aliases[id] = a; else delete aliases[id]; await saveCfg({ aliases }); toast('已保存'); closeModal(); renderLocalVersions(); });
          body.querySelector('#d-open').addEventListener('click', () => inv('shell.openPath', i.dir));
          body.querySelector('#d-launch').addEventListener('click', () => { closeModal(); state.lastVersion = id; switchTab('game').then(() => { const s = $('#g-ver'); if (s) s.value = id; }); });
        });
      } catch (e) { toast('读详情失败：' + e.message); }
    });
    row.querySelector('[data-act="open"]').addEventListener('click', () => inv('shell.openPath', `${state.cfg.game_dir}/versions/${id}`));
    row.querySelector('[data-act="del"]').addEventListener('click', () => {
      openModal('删除实例 · ' + id, `<p>将递归删除 <span class="mono">${esc(state.cfg.game_dir)}/versions/${esc(id)}</span>，不可恢复。</p><div class="row" style="margin-top:14px"><button class="btn danger" id="del-yes">确认删除</button><button class="btn ghost" id="del-no">取消</button></div>`, (body) => {
        body.querySelector('#del-no').addEventListener('click', closeModal);
        body.querySelector('#del-yes').addEventListener('click', async () => {
          try { await inv('fs.delete', `${state.cfg.game_dir}/versions/${id}`, true); toast('已删除 ' + id); closeModal(); renderVersions(); }
          catch (e) { toast('删除失败：' + e.message); }
        });
      });
    });
  });
}

let remoteCache = null;
async function renderOnlineVersions() {
  const box = $('#v-body');
  box.innerHTML = `<div class="row" style="margin-bottom:10px"><input type="text" id="o-q" class="grow" placeholder="搜索版本号，如 1.21.4 / 1.20.1 / 26.3"><select id="o-type" style="width:120px"><option value="">全部<br>类型</option><option value="release">正式</option><option value="snapshot">快照</option><option value="old_beta">远古 beta</option><option value="old_alpha">远古 alpha</option></select><button class="btn sm ghost" id="o-refresh">刷新清单</button></div><div id="o-list"><div class="empty">加载版本清单…</div></div>`;
  const load = async (force) => {
    try {
      if (!remoteCache || force) remoteCache = await inv('net.remoteVersions');
      draw();
    } catch (e) { $('#o-list').innerHTML = `<div class="empty">拉取清单失败（离线或网络受限）：${esc(e.message)}</div>`; }
  };
  const draw = () => {
    const q = ($('#o-q').value || '').trim().toLowerCase(); const ty = $('#o-type').value;
    const rows = remoteCache.filter((v) => (!q || v.id.toLowerCase().includes(q)) && (!ty || v.type === ty)).slice(0, 120);
    $('#o-list').innerHTML = rows.length ? rows.map((v) => `<div class="list-item"><div class="grow"><div class="title">${esc(v.id)}</div><div class="sub">${esc(v.type)} · ${esc((v.releaseTime || '').slice(0, 10))}</div></div><button class="btn sm primary" data-inst="${esc(v.id)}">${T('btn.install')}</button></div>`).join('') : '<div class="empty">没有匹配的版本</div>';
    $$('#o-list [data-inst]').forEach((b) => b.addEventListener('click', async () => {
      if (!state.cfg.game_dir) { toast('请先在「我的」设置游戏目录'); return; }
      b.disabled = true; b.textContent = '安装中…';
      try {
        const r = await inv('net.installVersion', state.cfg.game_dir, b.dataset.inst, { mirror: state.cfg.download_source === 'bmclapi' });
        toast(`已安装 ${r.versionId}（${r.libraries} 个库 / ${r.assets} 个资源）`); b.textContent = '已安装';
        await refreshVersions();
      } catch (e) { toast('安装失败：' + e.message); b.disabled = false; b.textContent = T('btn.install'); }
    }));
  };
  $('#o-q').addEventListener('input', () => remoteCache && draw());
  $('#o-type').addEventListener('change', () => remoteCache && draw());
  $('#o-refresh').addEventListener('click', () => { remoteCache = null; $('#o-list').innerHTML = '<div class="empty">加载版本清单…</div>'; load(true); });
  await load(false);
}

function renderFabric() {
  $('#v-body').innerHTML = `<div class="card">
    <div class="row"><input type="text" id="f-mc" style="width:160px" placeholder="MC 版本，如 1.21.4" value="1.21.4"><button class="btn" id="f-find">查询 Fabric 加载器</button><span class="dim" id="f-tip"></span></div>
    <div id="f-list" style="margin-top:10px"></div>
  </div>`;
  $('#f-find').addEventListener('click', async () => {
    const mc = $('#f-mc').value.trim(); if (!mc) { toast('请输入 MC 版本'); return; }
    $('#f-list').innerHTML = '<div class="dim">查询中…</div>';
    try {
      const arr = await inv('net.fabricLoaders', mc);
      if (!arr.length) { $('#f-list').innerHTML = '<div class="empty">该 MC 版本没有 Fabric 加载器</div>'; return; }
      const stable = arr.filter((x) => x.stable).slice(0, 3); const show = (stable.length ? stable : arr.slice(0, 5));
      $('#f-list').innerHTML = show.map((x) => `<div class="list-item"><div class="grow"><div class="title">fabric-loader-${esc(x.version)}-${esc(mc)}</div><div class="sub">${x.stable ? '稳定版' : '快照/测试版'}</div></div><button class="btn sm primary" data-fab="${esc(x.version)}">${T('btn.install')}</button></div>`).join('');
      $$('#f-list [data-fab]').forEach((b) => b.addEventListener('click', async () => {
        if (!state.cfg.game_dir) { toast('请先在「我的」设置游戏目录'); return; }
        b.disabled = true; b.textContent = '安装中…';
        try { const r = await inv('net.installFabric', state.cfg.game_dir, mc, b.dataset.fab); toast('已安装 ' + r.id); b.textContent = '已安装'; await refreshVersions(); }
        catch (e) { toast('安装失败：' + e.message); b.disabled = false; b.textContent = T('btn.install'); }
      }));
    } catch (e) { $('#f-list').innerHTML = `<div class="empty">查询失败：${esc(e.message)}</div>`; }
  });
}

function renderMrpack() {
  $('#v-body').innerHTML = `<div class="card"><p>选择 Modrinth 整合包（<span class="mono">.mrpack</span>）安装到当前游戏目录：按清单下载文件（sha1 校验）并解压 overrides/client-overrides。</p><div class="row" style="margin-top:12px"><button class="btn primary" id="m-pick">选择 .mrpack 文件</button><span class="dim" id="m-tip"></span></div></div>`;
  $('#m-pick').addEventListener('click', async () => {
    if (!state.cfg.game_dir) { toast('请先在「我的」设置游戏目录'); return; }
    const f = await inv('dialog.pickFile', [{ name: 'Modrinth 整合包', extensions: ['mrpack', 'zip'] }]);
    if (!f) return;
    $('#m-tip').textContent = '安装中（看顶部进度）…'; $('#m-pick').disabled = true;
    try { const r = await inv('net.installMrpack', state.cfg.game_dir, f); toast(`整合包 ${r.name || ''} 已安装：${r.files} 个文件，${r.overrides} 个覆盖文件`); $('#m-tip').textContent = `完成：${r.files} 文件 / ${r.overrides} 覆盖`; await refreshVersions(); }
    catch (e) { toast('整合包安装失败：' + e.message); $('#m-tip').textContent = '失败：' + e.message; }
    finally { $('#m-pick').disabled = false; }
  });
}

// ───────────────────────────── 站点 Tab ─────────────────────────────

let siteCat = '全部';
async function renderSites() {
  const v = $('#view');
  const cats = ['全部', ...new Set(window.GCL_SITES.map((s) => s.cat))];
  v.innerHTML = `<div class="wrap">
    <div class="row" style="margin-bottom:12px"><input type="text" id="s-q" placeholder="搜站点名 / 域名 / 描述" class="grow"></div>
    <div class="row" style="flex-wrap:wrap;gap:6px;margin-bottom:12px" id="s-cats">${cats.map((c) => `<button class="chip" data-cat="${esc(c)}" aria-pressed="${siteCat === c}">${esc(c)}</button>`).join('')}</div>
    <div class="site-grid" id="s-grid"></div>
  </div>`;
  const draw = () => {
    const q = ($('#s-q').value || '').trim().toLowerCase();
    const rows = window.GCL_SITES.filter((s) => (siteCat === '全部' || s.cat === siteCat) && (!q || (s.name + s.host + s.desc).toLowerCase().includes(q)));
    $('#s-grid').innerHTML = rows.length ? rows.map((s) => `<button class="site-card" data-url="${esc(s.url)}"><b>${esc(s.name)}</b><div class="host">${esc(s.host)} · ${esc(s.cat)}</div><div class="dim" style="margin-top:6px">${esc(s.desc)}</div></button>`).join('') : '<div class="empty">没有匹配的站点</div>';
    $$('#s-grid .site-card').forEach((b) => b.addEventListener('click', () => inv('shell.openExternal', b.dataset.url).catch((e) => toast(e.message))));
  };
  $('#s-q').addEventListener('input', draw);
  $('#s-cats').addEventListener('click', (e) => { const b = e.target.closest('[data-cat]'); if (!b) return; siteCat = b.dataset.cat; $$('#s-cats .chip').forEach((c) => c.setAttribute('aria-pressed', String(c === b))); draw(); });
  draw();
}

// ───────────────────────────── 我的 Tab ─────────────────────────────

async function renderMe() {
  const v = $('#view'); const c = state.cfg; const info = state.info;
  try { state.javas = await inv('engine.detectJavas', c.java_path || undefined); } catch (_) { state.javas = []; }
  const langs = [['zh_CN', '简体中文'], ['zh_TW', '繁體中文'], ['en_US', 'English']];
  v.innerHTML = `<div class="wrap">
    <div class="sec-title">运行环境</div>
    <div class="card">
      <div class="field-row"><label class="field">${T('label.gameDir')}</label><div class="row"><input type="text" id="m-gamedir" class="grow" value="${esc(c.game_dir)}"><button class="btn sm" id="m-gamedir-pick">选择</button></div></div>
      <div class="field-row"><label class="field">${T('label.java')}（自动检测 ${state.javas.length} 个）</label>
        <div class="row"><select id="m-java" class="grow"><option value="">（手动填写）</option>${state.javas.map((j) => `<option value="${esc(j.path)}" ${j.path === c.java_path ? 'selected' : ''}>${esc(j.path)}${j.version ? ' · Java ' + j.version : ''}</option>`).join('')}</select><button class="btn sm ghost" id="m-java-rescan">${T('btn.detect')}</button></div>
        <div class="row" style="margin-top:6px"><input type="text" id="m-java-manual" class="grow" value="${esc(c.java_path)}" placeholder="javaw.exe / java 的完整路径"></div>
      </div>
      <div class="row">
        <div class="grow field-row"><label class="field">${T('label.memory')}</label><input type="number" id="m-mem" min="256" max="65536" step="256" value="${c.memory_mb}"></div>
        <div class="grow field-row"><label class="field">${T('label.source')}</label><select id="m-src"><option value="official" ${c.download_source === 'official' ? 'selected' : ''}>官方（piston-meta / libraries.minecraft.net）</option><option value="bmclapi" ${c.download_source === 'bmclapi' ? 'selected' : ''}>BMCLAPI 镜像（国内）</option></select></div>
      </div>
      <div class="field-row"><label class="field">${T('label.jvmArgs')}</label><input type="text" id="m-jvm" value="${esc(c.jvm_args)}" placeholder="如 -XX:+UseG1GC -Dfile.encoding=UTF-8"></div>
      <div class="row"><label class="muted grow">${T('label.isolation')}（每个版本独立 saves/mods）</label><input type="checkbox" id="m-iso" ${c.version_isolation ? 'checked' : ''}></div>
      <div class="row"><label class="muted grow">永远用最新版本存档（B4）</label><input type="checkbox" id="m-latest" ${c.always_latest_save ? 'checked' : ''}></div>
      <div class="row"><label class="muted grow">首页卡片直开游戏（U6）</label><input type="checkbox" id="m-card" ${c.card_launch ? 'checked' : ''}></div>
      <div class="row"><label class="muted grow">${T('label.language')}</label><select id="m-lang" style="width:180px">${langs.map(([k, n]) => `<option value="${k}" ${c.language === k ? 'selected' : ''}>${n}</option>`).join('')}</select></div>
      <div class="row" style="margin-top:14px"><button class="btn primary" id="m-save">${T('btn.apply')}</button><button class="btn" id="m-java-auto">自动选择 Java</button><span class="dim" id="m-save-tip"></span></div>
    </div>

    <div class="sec-title">账号</div>
    <div class="card">
      <div id="m-accounts"></div>
      <div class="row" style="margin-top:10px"><input type="text" id="m-acc-name" class="grow" placeholder="新增离线账号的玩家名"><button class="btn" id="m-acc-add">添加离线账号</button></div>
      <div class="row" style="margin-top:10px"><input type="text" id="m-ms-cid" class="grow" value="${esc(c.ms_client_id || '')}" placeholder="微软设备码登录需要 Azure 应用 Client ID（可选）"><button class="btn" id="m-ms-start">微软正版登录</button></div>
      <div class="dim" id="m-ms-box" style="margin-top:6px"></div>
      <div class="row" style="margin-top:10px"><input type="text" id="m-al-api" class="grow" placeholder="外置登录服务器地址（Yggdrasil API 根，如 https://skin.example.com/api/yggdrasil）"></div>
      <div class="row" style="margin-top:6px"><input type="text" id="m-al-user" class="grow" placeholder="外置登录邮箱 / 用户名"><input type="password" id="m-al-pass" class="grow" placeholder="密码"><button class="btn" id="m-al-login">外置登录</button></div>
      <div class="dim" id="m-al-box" style="margin-top:6px">外置登录（authlib-injector）：启动时自动注入 <span class="mono">-javaagent:authlib-injector.jar=服务器地址</span> 与 <span class="mono">-Dauthlibinjector.yggdrasil.prefetched</span>，注入器 jar 在首次使用时下载并校验 SHA-256。</div>
    </div>

    <div class="sec-title">外观与贴图（含 3D 绘画）</div>
    <div class="card">
      <div class="row" style="flex-wrap:wrap;gap:6px">
        <button class="btn sm primary" id="m-paint">打开 3D 绘画</button>
        <button class="btn sm" id="m-look-import">导入 PNG 到当前类</button>
        <button class="btn sm ghost" id="m-look-pack">生成资源包 zip</button>
        <button class="btn sm ghost" id="m-look-site">皮肤站（littleskin.cn）</button>
      </div>
      <div id="m-looks" style="margin-top:10px"></div>
    </div>

    <div class="sec-title">建筑列表</div>
    <div class="card">
      <div class="row"><span class="muted grow">管理本机建筑 / 结构文件（.schem · .schematic · .litematic · .nbt · .mcstructure · .zip），目录 <span class="mono" id="m-build-dir">…</span></span><button class="btn sm" id="m-build-import">导入</button><button class="btn sm ghost" id="m-build-refresh">刷新</button></div>
      <div id="m-buildings" style="margin-top:10px" class="dim">读取中…</div>
    </div>

    <div class="sec-title">补丁中心</div>
    <div class="card">
      <div class="row"><span class="muted grow">清单 Ed25519 验签通过后安装；逐文件校验 SHA-256；启用中的补丁在启动时追加其 JVM 参数（安全模式不追加）</span><button class="btn sm" id="m-patch-refresh">刷新清单</button></div>
      <div id="m-patches" style="margin-top:10px" class="dim">读取中…</div>
    </div>

    <div class="sec-title">崩溃与日志</div>
    <div class="card"><div id="m-crash" class="dim">读取中…</div></div>

    <div class="sec-title">配置</div>
    <div class="card">
      <div class="row"><button class="btn" id="m-export">${T('btn.export')}</button><button class="btn" id="m-import">${T('btn.importCfg')}</button><span class="dim">${esc(c === null ? '' : 'gcl-config.json')}</span></div>
      <div class="dim" style="margin-top:6px">配置单源：<span class="mono">${esc(info ? info.configDir + '/gcl-config.json' : '')}</span></div>
    </div>

    <div class="sec-title">关于</div>
    <div class="card">
      <dl class="kv">
        <dt>GCL</dt><dd>1.8.3（Electron 桌面端）</dd>
        <dt>Electron</dt><dd>${info ? esc(info.electron || '—') : '—'} · Node ${info ? esc(info.node) : '—'} · ${info ? esc(info.os + ' / ' + info.arch) : ''}</dd>
        <dt>许可</dt><dd>GPL-3.0（与原 GCL / Fold Craft Launcher 一致）</dd>
        <dt>致谢</dt><dd>FCL、Fold Craft Launcher 贡献者、Mojang、FabricMC、Modrinth</dd>
      </dl>
      <div class="row" style="margin-top:10px;flex-wrap:wrap"><button class="btn sm ghost" data-url="https://gclteam.github.io/GCL-MC/">官网</button><button class="btn sm ghost" data-url="https://github.com/GCLTeam/GCL-MC">GitHub</button><button class="btn sm ghost" data-url="https://github.com/GCLTeam/GCL-MC/blob/main/LICENSE">用户协议 / 许可</button></div>
      <div class="dim" style="margin-top:8px">隐私：本应用不收集、不上传任何个人信息；联网只用于你主动触发的版本/模组下载与账号登录。</div>
    </div>
  </div>`;

  renderAccounts();
  renderLooks();
  renderPatches();
  loadCrash();
  loadBuildings();
  $('#m-build-import').addEventListener('click', async () => {
    try { const r = await inv('buildings.import'); toast(`已导入 ${r.imported} 个建筑文件${r.skipped ? `（跳过 ${r.skipped} 个不支持的文件）` : ''}`); loadBuildings(); } catch (e) { toast('导入失败：' + e.message); }
  });
  $('#m-build-refresh').addEventListener('click', loadBuildings);

  $('#m-gamedir-pick').addEventListener('click', async () => { const d = await inv('dialog.pickDir'); if (d) { $('#m-gamedir').value = d; } });
  $('#m-java').addEventListener('change', (e) => { if (e.target.value) $('#m-java-manual').value = e.target.value; });
  $('#m-java-rescan').addEventListener('click', () => renderMe());
  $('#m-java-auto').addEventListener('click', () => { if (state.javas.length) { $('#m-java-manual').value = state.javas[0].path; toast('已填入首个候选 Java'); } else toast('没有检测到 Java'); });
  $('#m-save').addEventListener('click', async () => {
    const memory = Number($('#m-mem').value) || 2048;
    await saveCfg({ game_dir: $('#m-gamedir').value.trim(), java_path: $('#m-java-manual').value.trim(), memory_mb: memory, download_source: $('#m-src').value, jvm_args: $('#m-jvm').value.trim(), version_isolation: $('#m-iso').checked, always_latest_save: $('#m-latest').checked, card_launch: $('#m-card').checked, language: $('#m-lang').value });
    $('#m-save-tip').textContent = '已写入 gcl-config.json';
    toast(T('msg.saved')); applyStaticTexts(); renderMe();
  });
  $('#m-lang').addEventListener('change', async (e) => { await saveCfg({ language: e.target.value }); applyStaticTexts(); toast(T('msg.saved')); });
  $('#m-acc-add').addEventListener('click', async () => {
    const name = $('#m-acc-name').value.trim(); if (!name) { toast('请输入玩家名'); return; }
    const accounts = [...(state.cfg.accounts || [])];  // 必须读最新 state.cfg（saveCfg 会换新对象，闭包里的 c 是旧值）
    if (accounts.some((a) => a.type === 'offline' && a.name === name)) { toast('已有同名离线账号'); return; }
    accounts.push({ type: 'offline', name, uuid: await inv('engine.offlineUuid', name).catch(() => '') });
    await saveCfg({ accounts, account_name: name });
    toast('已添加离线账号 ' + name); renderAccounts();
  });
  $('#m-ms-start').addEventListener('click', async () => {
    const cid = $('#m-ms-cid').value.trim(); if (!cid) { toast('请先填 Azure 应用 Client ID'); return; }
    await saveCfg({ ms_client_id: cid });
    const box = $('#m-ms-box');
    try {
      const dc = await inv('net.msStart', cid);
      box.innerHTML = `请在浏览器打开 <a href="#" id="ms-link" style="color:#3DDC97">${esc(dc.verification_uri || 'https://www.microsoft.com/link')}</a> 并输入代码 <b class="mono">${esc(dc.user_code || '')}</b>（${Math.round((dc.expires_in || 900) / 60)} 分钟内有效）…`;
      $('#ms-link').addEventListener('click', (e) => { e.preventDefault(); inv('shell.openExternal', dc.verification_uri || 'https://www.microsoft.com/link'); });
      const timer = setInterval(async () => {
        try {
          const r = await inv('net.msPoll', cid, dc.device_code);
          if (r.pending) return;
          clearInterval(timer);
          box.textContent = '微软授权成功，正在验证游戏所有权…';
          const mc = await inv('net.msAuthMc', r.accessToken);
          const accounts = [...(state.cfg.accounts || []).filter((a) => a.name !== mc.name || a.type !== 'microsoft')];
          accounts.push({ type: 'microsoft', name: mc.name, uuid: mc.uuid, accessToken: mc.accessToken, refreshToken: r.refreshToken, xuid: mc.xuid });
          await saveCfg({ accounts, account_name: mc.name });
          box.textContent = '已登录：' + mc.name; renderAccounts();
        } catch (e) { clearInterval(timer); box.textContent = '登录失败：' + e.message; }
      }, Math.max(5, dc.interval || 5) * 1000);
    } catch (e) { box.textContent = '发起登录失败：' + e.message; }
  });
  $('#m-al-login').addEventListener('click', async () => {
    const apiRoot = $('#m-al-api').value.trim(); const user = $('#m-al-user').value.trim(); const pass = $('#m-al-pass').value;
    const box = $('#m-al-box');
    if (!apiRoot || !user || !pass) { box.textContent = '请填服务器地址、用户名和密码'; return; }
    box.textContent = '正在登录…';
    try {
      const acc = await inv('net.authlibLogin', apiRoot, user, pass);
      const accounts = [...(state.cfg.accounts || []).filter((a) => !(a.type === 'authlib' && a.name === acc.name && a.apiRoot === acc.apiRoot)), acc];
      await saveCfg({ accounts, account_name: acc.name });
      $('#m-al-pass').value = '';
      box.textContent = '已登录：' + acc.name + (acc.serverName ? '（' + acc.serverName + '）' : '');
      renderAccounts(); toast('外置登录成功：' + acc.name);
    } catch (e) { box.textContent = '登录失败：' + e.message; }
  });
  $('#m-patch-refresh').addEventListener('click', () => renderPatches(true));
  $('#m-paint').addEventListener('click', openPainter);
  $('#m-look-import').addEventListener('click', async () => { const r = await inv('look.importPng', window.__lookType || 'skin').catch((e) => ({ error: e.message })); if (r && r.name) { toast('已导入 ' + r.name + (r.warn ? '（' + r.warn + '）' : '')); } else if (r && r.error) toast(r.error); renderLooks(); });
  $('#m-look-pack').addEventListener('click', async () => {
    if (!state.cfg.game_dir) { toast('请先在「我的」设置游戏目录'); return; }
    try { const r = await inv('look.buildPack', state.cfg.game_dir + '/resourcepacks/GCL-look.zip', {}); toast(`资源包已生成（${r.entries} 个文件，${fmtSize(r.bytes)}）`); } catch (e) { toast('生成失败：' + e.message); }
  });
  $('#m-look-site').addEventListener('click', () => inv('shell.openExternal', 'https://littleskin.cn').catch((e) => toast(e.message)));
  $$('[data-url]', v).forEach((b) => b.addEventListener('click', () => inv('shell.openExternal', b.dataset.url).catch((e) => toast(e.message))));
  $('#m-export').addEventListener('click', async () => {
    const txt = await inv('config.export', state.cfg);
    openModal('导出配置', `<p>当前配置（${txt.length} 字节，version 恒为 1.8.0）：</p><textarea class="mono" rows="14" style="width:100%">${esc(txt)}</textarea>`, (body) => { body.querySelector('textarea').select(); });
  });
  $('#m-import').addEventListener('click', () => {
    openModal('导入配置', `<p>粘贴 gcl-config.json 内容：</p><textarea id="imp-txt" class="mono" rows="12" style="width:100%" placeholder='{"version":"1.8.0",...}'></textarea><div class="row" style="margin-top:10px"><button class="btn primary" id="imp-ok">导入</button></div>`, (body) => {
      body.querySelector('#imp-ok').addEventListener('click', async () => {
        try { const cfg = await inv('config.import', body.querySelector('#imp-txt').value); await saveCfg(cfg); toast('配置已导入'); closeModal(); renderMe(); } catch (e) { toast('导入失败：' + e.message); }
      });
    });
  });
}

async function loadBuildings() {
  const box = $('#m-buildings');
  if (!box) return;
  const dirEl = $('#m-build-dir');
  try { if (dirEl) dirEl.textContent = await inv('buildings.dir'); } catch (_) { /* 目录显示失败不影响列表 */ }
  let list = [];
  try { list = await inv('buildings.list'); } catch (e) { box.textContent = '读取建筑列表失败：' + e.message; return; }
  if (!list.length) { box.innerHTML = '<span class="dim">还没有建筑文件。点「导入」添加本机的 .schem / .litematic 等结构文件，或放进上面的目录。</span>'; return; }
  box.innerHTML = list.map((b) => `<div class="row" style="padding:6px 0;border-bottom:1px solid rgba(255,255,255,0.06)">
      <div class="grow"><b>${esc(b.name)}</b><div class="dim">${esc(b.category)} · ${b.ext.replace('.', '').toUpperCase()} · ${(b.size / 1024).toFixed(1)} KB</div></div>
      <button class="btn sm ghost" data-bdel="${esc(b.rel)}">删除</button>
    </div>`).join('');
  box.querySelectorAll('[data-bdel]').forEach((btn) => btn.addEventListener('click', async () => {
    if (!window.confirm('确认删除「' + btn.parentElement.querySelector('b').textContent + '」？此操作不可恢复。')) return;
    try { await inv('buildings.delete', btn.dataset.bdel); toast('已删除'); loadBuildings(); } catch (e) { toast('删除失败：' + e.message); }
  }));
}

async function renderPatches(force) {
  const box = $('#m-patches'); if (!box) return;
  let manifest = null; let state_ = {};
  try { state_ = await inv('patch.state'); } catch (_) { state_ = {}; }
  try { manifest = await inv('net.patchManifest', !!force); } catch (e) {
    box.innerHTML = `<div class="dim">清单获取失败：${esc(e.message)}</div>` + patchRows(state_, null);
    bindPatchRows(box, null); return;
  }
  box.innerHTML = `${patchRows(state_, manifest)}<div class="dim" style="margin-top:6px">清单签名：ed25519（${esc(manifest.key_id || '')}）· 共 ${(manifest.patches || []).length} 个补丁</div>`;
  bindPatchRows(box, manifest);
}
function patchRows(st, manifest) {
  const ids = new Set([...Object.keys(st), ...((manifest && manifest.patches) || []).map((p) => p.id)]);
  const rows = [];
  for (const id of ids) {
    const local = st[id]; const remote = manifest ? (manifest.patches || []).find((p) => p.id === id) : null;
    const name = (local && local.name) || (remote && remote.name) || id;
    const desc = (remote && remote.description) || '';
    const stTxt = local ? `已安装 v${esc(local.version)} · ${local.enabled ? '已启用' : '已停用'}` : '未安装';
    const btn = local
      ? `<button class="btn sm" data-pt="${esc(id)}" data-on="${local.enabled ? '0' : '1'}">${local.enabled ? '停用' : '启用'}</button><button class="btn sm danger" data-pu="${esc(id)}">卸载</button>`
      : (remote ? `<button class="btn sm primary" data-pi="${esc(id)}">安装</button>` : '');
    rows.push(`<div class="list-item"><div class="grow"><div class="title">${esc(name)} <span class="mono dim">${esc(id)}</span></div><div class="sub">${esc(desc)}</div><div class="sub dim">${stTxt}</div></div>${btn}</div>`);
  }
  return rows.length ? rows.join('') : '<div class="dim">清单里没有补丁</div>';
}
function bindPatchRows(box, manifest) {
  $$('[data-pi]', box).forEach((b) => b.addEventListener('click', async () => {
    b.disabled = true; toast('正在安装补丁…');
    try { const r = await inv('patch.install', manifest, b.dataset.pi); toast('已安装 ' + r.name + ' v' + r.version); } catch (e) { toast('安装失败：' + e.message); }
    renderPatches(false);
  }));
  $$('[data-pt]', box).forEach((b) => b.addEventListener('click', async () => { try { await inv('patch.toggle', b.dataset.pt, b.dataset.on === '1'); } catch (e) { toast(e.message); } renderPatches(false); }));
  $$('[data-pu]', box).forEach((b) => b.addEventListener('click', async () => { try { await inv('patch.uninstall', b.dataset.pu); toast('已卸载'); } catch (e) { toast(e.message); } renderPatches(false); }));
}

function renderAccounts() {
  const box = $('#m-accounts'); if (!box) return;
  const accs = state.cfg.accounts || [];
  if (!accs.length) { box.innerHTML = '<div class="dim">还没有账号（离线账号可直接添加）</div>'; return; }
  box.innerHTML = accs.map((a, i) => `<div class="list-item"><div class="grow"><div class="title">${esc(a.name)} <span class="dim">${a.type === 'microsoft' ? '微软正版' : a.type === 'authlib' ? '外置登录' : '离线'}</span></div><div class="sub mono">${esc(a.uuid || '')}</div></div>${a.name === state.cfg.account_name ? '<span class="chip" aria-pressed="true">当前</span>' : `<button class="btn sm" data-use="${i}">切换</button>`}<button class="btn sm danger" data-rm="${i}">删除</button></div>`).join('');
  $$('[data-use]', box).forEach((b) => b.addEventListener('click', async () => { const a = accs[Number(b.dataset.use)]; await saveCfg({ account_name: a.name }); renderAccounts(); toast('当前账号：' + a.name); }));
  $$('[data-rm]', box).forEach((b) => b.addEventListener('click', async () => { const a = accs[Number(b.dataset.rm)]; const list = accs.filter((_, i) => i !== Number(b.dataset.rm)); await saveCfg({ accounts: list, account_name: state.cfg.account_name === a.name ? (list[0] ? list[0].name : '') : state.cfg.account_name }); renderAccounts(); }));
}

let looksExpanded = false;
async function renderLooks() {
  const box = $('#m-looks'); if (!box) return;
  const types = window.LOOK_TYPES;
  const rows = [];
  for (const k of Object.keys(types)) {
    let list = [];
    try { list = await inv('look.list', k); } catch (_) { /* ignore */ }
    const t = types[k];
    rows.push(`<div class="list-item"><div class="grow"><div class="title">${t.title} <span class="dim">${t.w}×${t.h}</span></div><div class="sub">${list.length ? list.map((x) => esc(x.name) + (x.active ? '（当前）' : '')).join('、') : '还没有贴图'}</div></div><button class="btn sm" data-lt="${k}">选为当前类</button></div>`);
  }
  box.innerHTML = rows.join('');
  $$('[data-lt]', box).forEach((b) => b.addEventListener('click', () => { window.__lookType = b.dataset.lt; toast('当前类：' + types[b.dataset.lt].title + '（导入/绘画会用到）'); }));
}

async function loadCrash() {
  const box = $('#m-crash'); if (!box) return;
  try {
    // 期 F 复查修：隔离实例的崩溃报告看「上次启动的版本」，没有才退回第一个版本（原来固定查第一个版本）
    const isoVer = state.lastVersion || state.versions[0] || null;
    const list = await inv('engine.crashReports', state.cfg.game_dir, state.cfg.version_isolation ? isoVer : null);
    if (!list.length) { box.textContent = '没有崩溃报告'; return; }
    box.innerHTML = list.map((c) => `<div class="row" style="padding:4px 0"><span class="grow ellipsis">${esc(c.name)}</span><span class="dim">${fmtSize(c.size)} · ${fmtTime(c.time)}</span><button class="btn sm ghost" data-view="${esc(c.path)}">查看</button></div>`).join('');
    $$('[data-view]', box).forEach((b) => b.addEventListener('click', async () => { try { const txt = await inv('fs.readText', b.dataset.view, 200000); openModal('崩溃报告 · ' + b.dataset.view.split(/[\\/]/).pop(), `<pre class="mono" style="white-space:pre-wrap;margin:0">${esc(txt)}</pre>`); } catch (e) { toast('读取失败：' + e.message); } }));
  } catch (e) { box.textContent = '读取失败：' + e.message; }
}

async function openPainter() {
  const type = window.__lookType || 'skin';
  openModal('3D 绘画 · 外观与贴图', '<div id="painter"></div>', (body) => {
    const painter = new window.LookPainter(body.querySelector('#painter'), {
      list: (t) => inv('look.list', t),
      read: (t, name) => inv('look.read', t, name),
      save: (t, name, b64) => inv('look.save', t, name, b64),
    });
  });
}

// ───────────────────────────── 启动 ─────────────────────────────

async function boot() {
  if (!window.gcl) {
    $('#view').innerHTML = '<div class="wrap"><div class="empty">请用 <span class="mono">npm start</span>（Electron）打开本界面；浏览器预览没有后端。</div></div>';
    return;
  }
  try { state.info = await inv('app.info'); } catch (e) { toast('初始化失败：' + e.message); }
  state.cfg = await inv('config.load');
  if (!state.cfg.game_dir && state.info && state.info.defaultGameDir) state.cfg.game_dir = state.info.defaultGameDir;
  window.__gclLang = state.cfg.language;
  state.cfg = await inv('config.save', state.cfg);
  applyStaticTexts();
  $$('#tabbar .tab').forEach((b) => b.addEventListener('click', () => switchTab(b.dataset.tab)));
  $('#modal-close').addEventListener('click', closeModal);
  $('#modal').addEventListener('click', (e) => { if (e.target.id === 'modal') closeModal(); });
  $('#top-right').innerHTML = '<span class="dim" id="tr-ver"></span>';
  $('#tr-ver').textContent = 'v1.8.3 · ' + (state.info ? state.info.os + '/' + state.info.arch : '');
  if (window.gcl.on) {
    window.gcl.on('launch.exit', (r) => { if (r && r.code !== 0 && r.code !== null) toast(`${T('msg.exited')} ${r.code}`); else if (r && r.code === 0) toast(`${T('msg.exited')} 0`); });
  }
  await switchTab('game');
  maybeLatestSave().catch(() => { /* 静默：迁移提示失败不影响启动界面 */ });
}

// ───────────────────────────── 永远用最新版本存档（B4）：版本迁移弹窗（口径同手机端 GclLatestSave） ─────────────────────────────
function mcVerOf(id) { const m = String(id || '').match(/-(\d+\.\d+(?:\.\d+)?)$/); return m ? m[1] : String(id || ''); }
function cmpVer(a, b) {
  const pa = String(a || '').split(/[^0-9]+/).filter(Boolean).map(Number); const pb = String(b || '').split(/[^0-9]+/).filter(Boolean).map(Number);
  for (let i = 0; i < Math.max(pa.length, pb.length); i++) { const d = (pa[i] || 0) - (pb[i] || 0); if (d) return d; }
  return 0;
}
function instDirs(id) {
  const g = state.cfg.game_dir; const iso = !!state.cfg.version_isolation;
  return { from: iso ? `${g}/versions/${state.cfg.latest_instance}` : g, dst: iso ? `${g}/versions/${id}` : g, backup: `${g}/backups` };
}
async function doLatestMigrate(dstId, latestMc, force) {
  const { from, dst, backup } = instDirs(dstId);
  if (!force) {
    const pend = await inv('engine.pendingMigration', from, latestMc);
    if (pend.length) {
      const list = pend.slice(0, 12).map(esc).join('、') + (pend.length > 12 ? ` 等 ${pend.length} 项` : '');
      openModal('部分内容还没有 ' + latestMc + ' 版本', `<p>这些项的文件名不含最新版本号：${list}</p><div class="row" style="margin-top:14px"><button class="btn" id="ls-wait">等待（下次启动再提醒）</button><button class="btn primary" id="ls-force">强制用旧版本迁移</button><button class="btn ghost" id="ls-cancel">取消本次迁移</button></div>`, (body) => {
        body.querySelector('#ls-wait').addEventListener('click', closeModal);
        body.querySelector('#ls-cancel').addEventListener('click', closeModal);
        body.querySelector('#ls-force').addEventListener('click', () => { closeModal(); doLatestMigrate(dstId, latestMc, true); });
      });
      return;
    }
  }
  try {
    const r = await inv('engine.migrateSaves', from, dst, backup);
    if (!r.ok) { toast('迁移失败，已回滚：' + (r.error || '')); return; }
    await saveCfg({ latest_instance: dstId });
    toast(r.copied && r.copied.length ? `已迁移到 ${dstId}（${r.copied.join('、')}），备份在 ${r.backup}` : `已切到 ${dstId}（没有可迁移的内容）`);
  } catch (e) { toast('迁移失败：' + e.message); }
}
async function maybeLatestSave() {
  const cfg = state.cfg;
  if (!cfg.always_latest_save || !cfg.game_dir) return;
  if (!state.versions || !state.versions.length) return;
  let remote = [];
  try { remote = await inv('net.remoteVersions'); } catch (_) { return; }
  const rel = (Array.isArray(remote) ? remote : []).filter((v) => v && v.type === 'release').sort((a, b) => cmpVer(b.id, a.id))[0];
  if (!rel) return;
  const latest = rel.id;
  let inst = cfg.latest_instance || '';
  if (!inst || !state.versions.includes(inst)) inst = state.versions[0];
  const cur = mcVerOf(inst);
  if (cmpVer(latest, cur) <= 0) return;
  if ((cfg.muted_latest || []).includes(latest)) return;
  const prompt = (dstId) => openModal('Minecraft ' + latest + ' 已发布', `<p>当前最新存档实例是 ${esc(inst)}（Minecraft ${esc(cur)}）。最新正式版 ${esc(latest)} 已发布${dstId ? '' : '，但本地还没有安装这个版本'}。</p><div class="row" style="margin-top:14px">${dstId ? '<button class="btn primary" id="ls-now">立即迁移</button>' : '<button class="btn primary" id="ls-install">去全版本列表安装</button>'}<button class="btn ghost" id="ls-later">稍后</button><button class="btn ghost" id="ls-mute">不再提醒</button></div>`, (body) => {
    const mute = async () => { await saveCfg({ muted_latest: [...(cfg.muted_latest || []), latest] }); closeModal(); };
    body.querySelector('#ls-mute').addEventListener('click', mute);
    body.querySelector('#ls-later').addEventListener('click', closeModal);
    if (dstId) body.querySelector('#ls-now').addEventListener('click', () => { closeModal(); doLatestMigrate(dstId, latest, false); });
    else body.querySelector('#ls-install').addEventListener('click', () => { closeModal(); switchTab('versions'); });
  });
  const dst = state.versions.find((id) => mcVerOf(id) === latest);
  prompt(dst || '');
}
window.addEventListener('beforeunload', () => {});
document.addEventListener('DOMContentLoaded', boot);