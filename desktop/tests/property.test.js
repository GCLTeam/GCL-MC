'use strict';
// 属性测试（规则 15：修过的每个 bug 都变成属性测试；不上外部依赖，用带种子的伪随机生成器）。
// 统一命名：prop_bug_<编号>_<名字>（编号沿用桌面端自身 U 编号，与不足之处清单不是同一套；手机端无此脚本，用 verify_v180_f.py 静态门替代）。
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const crypto = require('crypto');
const E = require('../electron/engine.js');
const N = require('../electron/net.js');

function rng(seed) {
  let s = seed >>> 0;
  return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; };
}
const pick = (r, arr) => arr[Math.floor(r() * arr.length)];
function randStr(r, n, alpha = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-') {
  let s = ''; for (let i = 0; i < n; i++) s += alpha[Math.floor(r() * alpha.length)]; return s;
}
const N_ITER = 300;
function tmp(tag) { return fs.mkdtempSync(path.join(os.tmpdir(), `gcl_prop_${tag}_`)); }

test('prop_bug_U1_offline_uuid_matches_android：任意玩家名都是合法 v3 UUID 且算法=MD5("OfflinePlayer:"+name)', () => {
  const r = rng(101);
  for (let i = 0; i < N_ITER; i++) {
    const name = randStr(r, 1 + Math.floor(r() * 24), 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_ 中文§');
    const u = E.offlineUuid(name);
    assert.match(u, /^[0-9a-f]{8}-[0-9a-f]{4}-3[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    // 独立复算（Java UUID.nameUUIDFromBytes 同式）：MD5 后置 version=3 / variant=10xx
    const b = crypto.createHash('md5').update(Buffer.from('OfflinePlayer:' + name, 'utf8')).digest();
    b[6] = (b[6] & 0x0f) | 0x30; b[8] = (b[8] & 0x3f) | 0x80;
    const hx = b.toString('hex');
    const exp = `${hx.slice(0, 8)}-${hx.slice(8, 12)}-${hx.slice(12, 16)}-${hx.slice(16, 20)}-${hx.slice(20)}`;
    assert.strictEqual(u.length, 36);
    assert.strictEqual(u, exp);
  }
});

test('prop_maven_to_path：任意合法坐标 → 4 级相对路径、不含冒号、以 @ext 结尾；非法坐标返回 null', () => {
  const r = rng(202);
  for (let i = 0; i < N_ITER; i++) {
    const group = [randStr(r, 1 + Math.floor(r() * 4)), randStr(r, 1 + Math.floor(r() * 5)), randStr(r, 1 + Math.floor(r() * 3))].join('.');
    const art = randStr(r, 2 + Math.floor(r() * 8));
    const ver = randStr(r, 1 + Math.floor(r() * 6));
    const cls = r() < 0.5 ? randStr(r, 2 + Math.floor(r() * 6)) : '';
    const ext = r() < 0.3 ? pick(r, ['zip', 'tar', 'jar']) : '';
    const coord = `${group}:${art}:${ver}${cls ? ':' + cls : ''}${ext ? '@' + ext : ''}`;
    const p = E.mavenToPath(coord);
    assert.ok(p, coord);
    assert.ok(!p.includes(':'));
    assert.strictEqual(p.split('/').length, group.split('.').length + 3);
    assert.ok(p.endsWith('.' + (ext || 'jar')));
    assert.ok(p.startsWith(group.replace(/\./g, '/') + '/'));
  }
  for (const bad of ['', 'a', 'a:b', '::', 'a::1', 'a:b:', null, undefined, 123]) assert.strictEqual(E.mavenToPath(bad), null, String(bad));
});

test('prop_rules_allow：等价改写不变（末尾补同 action 规则）＋对当前系统 allow/disallow 的顺序语义', () => {
  const r = rng(303);
  const oss = ['windows', 'linux', 'osx'];
  const archs = ['x86', 'x86_64', 'arm64'];
  for (let i = 0; i < N_ITER; i++) {
    const rules = [];
    const n = Math.floor(r() * 5);
    for (let k = 0; k < n; k++) {
      const rule = { action: r() < 0.6 ? 'allow' : 'disallow' };
      if (r() < 0.6) rule.os = { name: pick(r, oss) };
      if (r() < 0.3) rule.os = { ...(rule.os || {}), arch: pick(r, archs) };
      rules.push(rule);
    }
    const osName = pick(r, oss); const arch = pick(r, archs);
    const a = E.rulesAllow(rules, osName, arch);
    const b = E.rulesAllow(rules, osName, arch);
    assert.strictEqual(a, b, '确定性');
    // 末尾追加一条对当前系统一定生效的 disallow → 结果必为 false
    const dis = E.rulesAllow([...rules, { action: 'disallow', os: { name: osName }, }], osName, arch);
    assert.strictEqual(dis, false);
    const allow = E.rulesAllow([...rules, { action: 'allow', os: { name: osName } }], osName, arch);
    assert.strictEqual(allow, true);
    // 含 true 的 features 规则永不匹配（离线启动）
    const feat = E.rulesAllow([{ action: 'allow', features: { is_demo_user: true } }], osName, arch);
    assert.strictEqual(feat, false);
  }
});

test('prop_is_protected_path_and_delete_guard：任何根/一级路径必被拒；正常二级以上路径可删', () => {
  const r = rng(404);
  for (let i = 0; i < N_ITER; i++) {
    const drive = pick(r, ['C', 'D', 'E', 'c']);
    const one = randStr(r, 3, 'abcdefABCDEF0123456789');
    for (const root of [`${drive}:\\`, `${drive}:/`, `${drive}:${one}`, `${drive}:\\${one}`, `${drive}:/${one}/`, `/${one}`, `/${one}/`]) {
      assert.ok(E.isProtectedPath(root), root);
    }
    const p = `/${randStr(r, 4)}/${randStr(r, 4)}/${randStr(r, 4)}`;
    assert.ok(!E.isProtectedPath(p), p);
  }
  // 受保护路径调用 fsDelete 必抛错（即使存在）
  const d = tmp('guard');
  const before = fs.readdirSync('/').length;
  for (const p of ['/', '/etc', 'C:\\Windows', os.homedir()]) assert.throws(() => E.fsDelete(p, true), /拒绝删除|不存在/);
  assert.strictEqual(fs.readdirSync('/').length, before);
  fs.rmSync(d, { recursive: true, force: true });
});

test('prop_fs_roundtrip_random_tree：随机文件树 copy → list → delete 后与原树一致', () => {
  const r = rng(505);
  for (let iter = 0; iter < 20; iter++) {
    const d = tmp('tree');
    const src = path.join(d, 'src');
    const files = [];
    const mk = (dir, depth) => {
      const n = 1 + Math.floor(r() * 3);
      for (let i = 0; i < n; i++) {
        const name = randStr(r, 1 + Math.floor(r() * 6));
        if (depth > 0 && r() < 0.4) { mk(path.join(dir, name), depth - 1); } else { fs.mkdirSync(dir, { recursive: true }); const p = path.join(dir, name); fs.writeFileSync(p, randStr(r, 1 + Math.floor(r() * 20))); files.push(path.relative(src, p)); }
      }
    };
    mk(src, 2);
    const dst = path.join(d, 'dst');
    const copied = E.fsCopy(src, dst);
    assert.strictEqual(copied, files.length);
    for (const f of files) assert.ok(fs.existsSync(path.join(dst, f)), f);
    E.fsDelete(dst, true);
    assert.ok(!fs.existsSync(dst));
    fs.rmSync(d, { recursive: true, force: true });
  }
});

test('prop_zip_roundtrip：任意条目集合 write→read 字节与名字完全一致', () => {
  const r = rng(606);
  for (let iter = 0; iter < 40; iter++) {
    const ents = [];
    const n = 1 + Math.floor(r() * 6);
    for (let i = 0; i < n; i++) {
      const name = randStr(r, 2 + Math.floor(r() * 8)) + '/' + randStr(r, 2 + Math.floor(r() * 6)) + '.bin';
      const len = Math.floor(r() * 500);
      ents.push({ name: name + '_' + i, data: crypto.randomBytes(len) });
    }
    const back = E.readZip(E.writeZip(ents));
    assert.strictEqual(back.length, ents.length);
    for (let i = 0; i < ents.length; i++) { assert.strictEqual(back[i].name, ents[i].name); assert.ok(back[i].data.equals(ents[i].data)); }
  }
});

test('prop_bug_U7_config_roundtrip：任意合法 GclConfig 导出→导入恒等（I3）且归一化幂等', () => {
  const r = rng(707);
  for (let i = 0; i < N_ITER; i++) {
    const raw = {
      version: pick(r, ['1.5', '1.7.5', '1.8.0', '9']),
      account_name: randStr(r, Math.floor(r() * 16)),
      java_path: r() < 0.5 ? `C:\\Program Files\\Java\\jdk-${17 + Math.floor(r() * 10)}\\bin\\javaw.exe` : '/usr/lib/jvm/java-17/bin/java',
      game_dir: r() < 0.5 ? `E:\\GCL\\mc_${Math.floor(r() * 1000)}` : `/home/u/mc ${Math.floor(r() * 10)}`,
      renderer: pick(r, ['auto', 'gl4es', 'ltw', 'angle', 'zink', 'weird']),
      theme: pick(r, ['dark', 'light', 'neon']),
      language: pick(r, ['zh_CN', 'zh_TW', 'en_US', 'fr_FR']),
      memory_mb: Math.floor(r() * 100000) - 500,
      jvm_args: randStr(r, Math.floor(r() * 30)),
      download_source: pick(r, ['official', 'bmclapi', 'fake']),
      version_isolation: r() < 0.5,
      accounts: r() < 0.5 ? [{ type: 'offline', name: randStr(r, 5), uuid: E.offlineUuid(randStr(r, 5)) }] : [],
      aliases: { [randStr(r, 4)]: randStr(r, 6) },
      ms_client_id: randStr(r, Math.floor(r() * 20)),
      always_latest_save: r() < 0.5,
      card_launch: r() < 0.5,
    };
    const norm = N.normalizeConfig(raw);
    assert.strictEqual(norm.version, '1.8.0');
    assert.ok(norm.memory_mb >= 256 && norm.memory_mb <= 65536);
    assert.ok(['official', 'bmclapi'].includes(norm.download_source));
    assert.ok(['dark', 'light'].includes(norm.theme));
    assert.ok(['zh_CN', 'zh_TW', 'en_US'].includes(norm.language));
    assert.deepStrictEqual(N.normalizeConfig(norm), norm, '幂等');
    assert.deepStrictEqual(N.importConfig(N.exportConfig(norm)), norm, '往返恒等');
  }
});

test('prop_bug_U2_natives_cache：同 jar 第二次必命中缓存；缓存清单内文件缺一即失效', () => {
  const r = rng(808);
  for (let iter = 0; iter < 15; iter++) {
    const d = tmp('natprop');
    const ents = [];
    const n = 1 + Math.floor(r() * 4);
    for (let i = 0; i < n; i++) ents.push({ name: `lib${i}.so`, data: crypto.randomBytes(16 + Math.floor(r() * 30)) });
    ents.push({ name: 'META-INF/MANIFEST.MF', data: 'x' });
    const jar = path.join(d, 'lib.jar');
    fs.writeFileSync(jar, E.writeZip(ents));
    const dest = path.join(d, 'out');
    const r1 = E.extractNatives(jar, dest);
    assert.strictEqual(r1.count, n);
    assert.strictEqual(r1.cached, false);
    assert.strictEqual(E.extractNatives(jar, dest).cached, true);
    const victim = `lib${Math.floor(r() * n)}.so`;
    fs.rmSync(path.join(dest, victim));
    const r3 = E.extractNatives(jar, dest);
    assert.strictEqual(r3.cached, false);
    assert.ok(fs.existsSync(path.join(dest, victim)));
    fs.rmSync(d, { recursive: true, force: true });
  }
});

test('prop_bug_I9_sha1_mismatch_rejected：下载校验不符必拒且不留半成品（本地 http 服务器）', async () => {
  const http = require('http');
  const payload = Buffer.from('GCL payload ' + Date.now());
  const good = crypto.createHash('sha1').update(payload).digest('hex');
  const srv = http.createServer((req, res) => { res.writeHead(200, { 'Content-Type': 'application/octet-stream' }); res.end(payload); });
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const port = srv.address().port;
  const d = tmp('sha');
  try {
    const okFile = path.join(d, 'ok.bin');
    await N.downloadFile(`http://127.0.0.1:${port}/ok`, okFile, good);
    assert.ok(fs.existsSync(okFile));
    assert.strictEqual(fs.readFileSync(okFile).equals(payload), true);
    const badFile = path.join(d, 'bad.bin');
    const bad = crypto.createHash('sha1').update('other').digest('hex');
    await assert.rejects(() => N.downloadFile([`http://127.0.0.1:${port}/bad`], badFile, bad, { timeoutMs: 5000 }), /sha1 校验不符/);
    assert.ok(!fs.existsSync(badFile));
    assert.ok(!fs.existsSync(badFile + '.gcltmp'));
    // 第二次下载（同 sha1）应命中缓存不再请求
    const cached = await N.downloadFile(`http://127.0.0.1:${port}/ok`, okFile, good);
    assert.strictEqual(cached.cached, true);
  } finally { srv.close(); fs.rmSync(d, { recursive: true, force: true }); }
});

test('prop_chain_cache_invalidation：版本 json 改动后计划缓存必失效（不返回旧计划）', () => {
  const d = tmp('inv');
  const game = path.join(d, 'game');
  const vdir = path.join(game, 'versions', '1.0');
  fs.mkdirSync(vdir, { recursive: true });
  fs.writeFileSync(path.join(vdir, '1.0.jar'), '');
  fs.writeFileSync(path.join(vdir, '1.0.json'), JSON.stringify({ id: '1.0', mainClass: 'a.Main', arguments: { game: ['--x', '${auth_player_name}'] } }));
  const opts = { gameDir: game, versionId: '1.0', javaPath: '/bin/java', playerName: 'Steve' };
  E.clearCaches();
  const p1 = E.buildLaunchPlan(opts);
  assert.ok(p1.args.includes('--x'));
  const p2 = E.buildLaunchPlan(opts);
  assert.strictEqual(p2.mainClass, 'a.Main');
  // 改 json：换主类与参数；签名变化 → 必须重算
  fs.writeFileSync(path.join(vdir, '1.0.json'), JSON.stringify({ id: '1.0', mainClass: 'b.Main2', arguments: { game: ['--y', '${auth_player_name}', '--ver', '${version_name}'] } }));
  const p3 = E.buildLaunchPlan(opts);
  assert.strictEqual(p3.mainClass, 'b.Main2');
  assert.ok(p3.args.includes('--y'));
  assert.ok(!p3.args.includes('--x'));
  assert.ok(p3.args.some((a) => a.includes('${') === false));
  fs.rmSync(d, { recursive: true, force: true });
});

test('prop_sub_no_placeholder_left：模板里的已知占位全部替换，无 ${ 残留', () => {
  const r = rng(909);
  const keys = ['auth_player_name', 'version_name', 'game_directory', 'assets_root', 'auth_uuid', 'classpath', 'natives_directory'];
  for (let i = 0; i < N_ITER; i++) {
    const vars = {}; for (const k of keys) vars[k] = randStr(r, 4);
    const tpl = keys.filter(() => r() < 0.7).map((k) => (r() < 0.5 ? '--' : '') + '${' + k + '}').join(' ') + ' --fixed';
    const out = E.sub(tpl, vars);
    assert.ok(!out.includes('${'), out);
    assert.ok(out.includes('--fixed'));
  }
});

test('prop_list_versions_invariant（I4）：返回的每个 id 都有 versions/<id>/<id>.json，且不缺不多', () => {
  const r = rng(1010);
  for (let iter = 0; iter < 15; iter++) {
    const d = tmp('versprop');
    const dir = path.join(d, 'versions');
    fs.mkdirSync(dir, { recursive: true });
    const expect = [];
    const n = Math.floor(r() * 8);
    for (let i = 0; i < n; i++) {
      const id = 'v' + randStr(r, 3);
      fs.mkdirSync(path.join(dir, id), { recursive: true });
      if (r() < 0.75) { fs.writeFileSync(path.join(dir, id, `${id}.json`), '{}'); if (!expect.includes(id)) expect.push(id); }
    }
    E.clearCaches();
    const got = E.listVersions(d);
    assert.deepStrictEqual(got, expect.sort());
    for (const id of got) assert.ok(fs.existsSync(path.join(dir, id, `${id}.json`)));
    fs.rmSync(d, { recursive: true, force: true });
  }
});