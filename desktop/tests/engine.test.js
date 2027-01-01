'use strict';
// GCL Desktop 引擎单测（node --test）：文件工具 / 规则 / 版本继承 / 原生库 / 启动计划 / 真实拉起 Java 进程
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { execFileSync } = require('child_process');
const E = require('../electron/engine.js');
const N = require('../electron/net.js');

const JDK = process.env.GCL_TEST_JDK || path.join(__dirname, '..', '..', '..', '_tools', 'jdk17', 'bin');
const hasJdk = fs.existsSync(path.join(JDK, process.platform === 'win32' ? 'javac.exe' : 'javac'));
const jdkBin = (n) => (hasJdk ? path.join(JDK, n) : n);

function tmp(tag) {
  const d = fs.mkdtempSync(path.join(os.tmpdir(), `gcl_engine_${tag}_`));
  return d;
}

test('fs 工具往返', () => {
  const d = tmp('ft');
  const sub = path.join(d, 'a', 'b.txt');
  assert.strictEqual(E.fsWriteText(sub, '你好 GCL'), Buffer.byteLength('你好 GCL', 'utf8'));
  assert.strictEqual(E.fsReadText(sub, 1000), '你好 GCL');
  assert.throws(() => E.fsReadText(sub, 2), /上限/);
  E.fsMkdir(path.join(d, 'empty'));
  const list = E.fsList(d);
  assert.strictEqual(list[0].name, 'a');
  assert.ok(list[0].isDir);
  assert.ok(list.find((e) => e.name === 'empty').isDir);
  assert.throws(() => E.fsDelete(path.join(d, 'a'), false), /目录非空/);
  const copied = path.join(d, 'copy');
  assert.ok(E.fsCopy(path.join(d, 'a'), copied) >= 1);
  assert.ok(fs.existsSync(path.join(copied, 'b.txt')));
  E.fsRename(copied, path.join(d, 'copy2'));
  assert.ok(fs.existsSync(path.join(d, 'copy2', 'b.txt')));
  E.fsDelete(path.join(d, 'copy2'), true);
  assert.ok(!fs.existsSync(path.join(d, 'copy2')));
  fs.rmSync(d, { recursive: true, force: true });
});

test('删除保护拦截根目录/盘符根/家目录', () => {
  for (const p of ['/', '', 'C:\\', 'C:\\Windows', 'C:']) assert.ok(E.isProtectedPath(p), p);
  for (const p of ['/tmp/foo', 'C:\\Users\\x\\game\\saves']) assert.ok(!E.isProtectedPath(p), p);
  assert.throws(() => E.fsDelete(os.homedir(), true), /拒绝删除/);
  const d = tmp('delguard');
  const f = path.join(d, 'x.txt');
  fs.writeFileSync(f, 'x');
  E.fsDelete(f, false);
  assert.ok(!fs.existsSync(f));
  fs.rmSync(d, { recursive: true, force: true });
});

test('rules / maven 解析', () => {
  const winOnly = [{ action: 'allow', os: { name: 'windows' } }];
  assert.ok(E.rulesAllow(winOnly, 'windows', 'x86_64'));
  assert.ok(!E.rulesAllow(winOnly, 'linux', 'x86_64'));
  const dis = [{ action: 'allow' }, { action: 'disallow', os: { name: 'osx' } }];
  assert.ok(!E.rulesAllow(dis, 'osx', 'x86_64'));
  assert.ok(E.rulesAllow(dis, 'linux', 'x86_64'));
  assert.ok(E.rulesAllow(undefined, 'linux', 'x86_64'));
  assert.ok(E.rulesAllow([], 'linux', 'x86_64'));
  assert.strictEqual(E.mavenToPath('com.mojang:brigadier:1.0.18'), 'com/mojang/brigadier/1.0.18/brigadier-1.0.18.jar');
  assert.strictEqual(E.mavenToPath('org.lwjgl:lwjgl:3.3.3:natives-linux'), 'org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar');
  assert.strictEqual(E.mavenToPath('a:b:1@zip'), 'a/b/1/b-1.zip');
  assert.strictEqual(E.mavenToPath('bad'), null);
});

test('离线 UUID 与安卓（Java UUID.nameUUIDFromBytes）一致', () => {
  // 固定向量由 JDK 17 实算：java U Steve 小明 "" "a b"
  assert.strictEqual(E.offlineUuid('Steve'), '5627dd98-e6be-3c21-b8a8-e92344183641');
  assert.strictEqual(E.offlineUuid('小明'), 'e1fa999f-d9e9-3419-bc01-2f51157a00e5');
  assert.strictEqual(E.offlineUuid(''), 'fc5bc365-aedf-30a8-8b89-04e462e29bde');
  assert.strictEqual(E.offlineUuid('a b'), 'b0a035fd-c7d0-387f-bcae-ee04bc1df1b0');
  assert.match(E.offlineUuid('AnyName'), /^[0-9a-f]{8}-[0-9a-f]{4}-3[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
});

test('zip 读写与安全条目', () => {
  const buf = E.writeZip([{ name: 'a/b.txt', data: 'hi gcl' }, { name: 'c.bin', data: Buffer.from([1, 2, 3]) }]);
  const ents = E.readZip(buf);
  assert.deepStrictEqual(ents.map((e) => e.name), ['a/b.txt', 'c.bin']);
  assert.strictEqual(ents[0].data.toString('utf8'), 'hi gcl');
  assert.ok(E.safeZipEntry('a/b.txt'));
  assert.ok(!E.safeZipEntry('../evil'));
  assert.ok(!E.safeZipEntry('/etc/x'));
  assert.ok(!E.safeZipEntry('C:/x'));
});

test('原生库解压带缓存（U2）：第二次命中缓存，jar 变动后失效重解压', () => {
  const d = tmp('nat');
  const jar = path.join(d, 'nat.jar');
  fs.writeFileSync(jar, E.writeZip([{ name: 'libdemo.so', data: 'native' }, { name: 'META-INF/MANIFEST.MF', data: 'x' }]));
  const dest = path.join(d, 'natives');
  const r1 = E.extractNatives(jar, dest);
  assert.strictEqual(r1.cached, false);
  assert.ok(fs.existsSync(path.join(dest, 'libdemo.so')));
  assert.ok(!fs.existsSync(path.join(dest, 'MANIFEST.MF')));
  const r2 = E.extractNatives(jar, dest);
  assert.strictEqual(r2.cached, true);
  fs.rmSync(path.join(dest, 'libdemo.so'));
  const r3 = E.extractNatives(jar, dest);
  assert.strictEqual(r3.cached, false); // 文件被删 → 重解压
  fs.writeFileSync(jar, E.writeZip([{ name: 'libdemo2.so', data: 'native2' }, { name: 'libdemo.so', data: 'x' }]));
  const r4 = E.extractNatives(jar, dest);
  assert.strictEqual(r4.cached, false); // jar 变了 → 失效
  fs.rmSync(d, { recursive: true, force: true });
});

test('listVersions 只认 versions/<id>/<id>.json', () => {
  const d = tmp('vers');
  const v = path.join(d, 'versions');
  fs.mkdirSync(path.join(v, '1.20.1'), { recursive: true });
  fs.writeFileSync(path.join(v, '1.20.1', '1.20.1.json'), '{}');
  fs.mkdirSync(path.join(v, 'broken'), { recursive: true });
  fs.mkdirSync(path.join(v, '20w14infinite'), { recursive: true });
  fs.writeFileSync(path.join(v, '20w14infinite', '20w14infinite.json'), '{}');
  E.clearCaches();
  assert.deepStrictEqual(E.listVersions(d), ['1.20.1', '20w14infinite']);
  fs.rmSync(d, { recursive: true, force: true });
});

test('继承环必须报错（I7）与缺库必须报错（I5）', () => {
  const d = tmp('cycle');
  const mk = (id, obj) => { fs.mkdirSync(path.join(d, 'versions', id), { recursive: true }); fs.writeFileSync(path.join(d, 'versions', id, `${id}.json`), JSON.stringify(obj)); };
  mk('A', { id: 'A', inheritsFrom: 'B', mainClass: 'x.Y' });
  mk('B', { id: 'B', inheritsFrom: 'A', mainClass: 'x.Y' });
  assert.throws(() => E.resolveVersion(d, 'A'), /出现环|嵌套过深/);
  mk('C', { id: 'C', mainClass: 'x.Y', libraries: [{ name: 'no:such:1.0' }] });
  assert.throws(() => E.buildLaunchPlan({ gameDir: d, versionId: 'C', javaPath: '/bin/true' }), /缺少依赖库/);
  fs.writeFileSync(path.join(d, 'versions', 'C', 'C.jar'), '');
  assert.throws(() => E.buildLaunchPlan({ gameDir: d, versionId: 'C', javaPath: '/bin/true' }), /缺少依赖库/);
  fs.rmSync(d, { recursive: true, force: true });
});

test('合成版本：继承、规则、classpath、原生库、真实拉起 Java 进程', { skip: !hasJdk && '无 JDK（设置 GCL_TEST_JDK）' }, async () => {
  const d = tmp('launch');
  const game = path.join(d, 'game');
  const ver = path.join(game, 'versions', '1.0-test');
  fs.mkdirSync(ver, { recursive: true });
  const libdir = path.join(game, 'libraries', 'demo', 'lib', '1.0');
  const natdir = path.join(game, 'libraries', 'demo', 'native', '1.0');
  fs.mkdirSync(libdir, { recursive: true });
  fs.mkdirSync(natdir, { recursive: true });
  fs.mkdirSync(path.join(game, 'libraries', 'winonly', 'w', '1.0'), { recursive: true });
  const marker = path.join(d, 'launched.txt');
  const src = path.join(d, 'src', 'demo');
  fs.mkdirSync(src, { recursive: true });
  fs.writeFileSync(path.join(src, 'Main.java'), `package demo; public class Main { public static void main(String[] a) { try { java.nio.file.Files.writeString(java.nio.file.Path.of("${marker.replace(/\\/g, '\\\\')}"), String.join("|", a)); } catch (Exception e) { throw new RuntimeException(e); } } }`);
  const classes = path.join(d, 'classes');
  execFileSync(jdkBin('javac'), ['-d', classes, path.join(src, 'Main.java')]);
  execFileSync(jdkBin('jar'), ['cf', path.join(libdir, 'lib-1.0.jar'), '-C', classes, '.']);
  fs.copyFileSync(path.join(libdir, 'lib-1.0.jar'), path.join(game, 'libraries', 'winonly', 'w', '1.0', 'w-1.0.jar'));
  const natjar = path.join(natdir, 'native-1.0-natives-' + E.osName() + '.jar');
  fs.writeFileSync(natjar, E.writeZip([{ name: 'libdemo.so', data: 'native' }]));
  const parentDir = path.join(game, 'versions', '1.0-parent');
  fs.mkdirSync(parentDir, { recursive: true });
  fs.writeFileSync(path.join(parentDir, '1.0-parent.json'), JSON.stringify({ id: '1.0-parent', mainClass: 'demo.Main', type: 'release', assets: '17', arguments: { jvm: ['-cp', '${classpath}'] }, libraries: [{ name: 'demo:lib:1.0', downloads: { artifact: { path: 'demo/lib/1.0/lib-1.0.jar' } } }] }));
  fs.writeFileSync(path.join(ver, '1.0-test.json'), JSON.stringify({
    id: '1.0-test', inheritsFrom: '1.0-parent', mainClass: 'demo.Main', type: 'release', assets: '17', assetIndex: { id: '17' },
    arguments: { game: ['--user', '${auth_player_name}', '--ver', '${version_name}'], jvm: ['-Djava.awt.headless=true'] },
    libraries: [{ name: `demo:native:1.0:natives-${E.osName()}`, natives: { [E.osName()]: `natives-${E.osName()}` }, downloads: { classifiers: { [`natives-${E.osName()}`]: { path: `demo/native/1.0/native-1.0-natives-${E.osName()}.jar` } } } }, { name: 'winonly:w:1.0', rules: [{ action: 'allow', os: { name: 'windows' } }] }],
  }));
  fs.writeFileSync(path.join(ver, '1.0-test.jar'), '');
  const opts = { gameDir: game, versionId: '1.0-test', javaPath: jdkBin('java'), playerName: 'Steve', maxMemoryMb: 256, extraJvmArgs: ['-Dgcl.test=1'], extraGameArgs: [] };
  const plan = E.buildLaunchPlan(opts);
  assert.strictEqual(plan.mainClass, 'demo.Main');
  assert.ok(plan.classpathCount >= 1);
  assert.strictEqual(plan.args.join(' ').includes('w-1.0.jar'), E.osName() === 'windows');
  assert.ok(fs.existsSync(path.join(plan.nativesDir, 'libdemo.so')));
  assert.ok(plan.args.includes('-Djava.awt.headless=true'));
  assert.ok(plan.args.join(' ').includes('--user Steve --ver 1.0-test'));
  assert.strictEqual(plan.uuid, E.offlineUuid('Steve'));
  // 内存入口生效（U3）：-Xmx 跟随配置
  assert.ok(plan.args.includes('-Xmx256m'));
  // 计划缓存：同一输入第二次命中（规则 13）
  E.clearCaches();
  E.buildLaunchPlan(opts); // miss（清缓存后首次）
  const before = E.caches.stats.planHits;
  E.buildLaunchPlan(opts);
  assert.strictEqual(E.caches.stats.planHits, before + 1);
  const res = await new Promise((resolve, reject) => {
    const r = E.launchVersion(opts, { onExit: (code) => resolve({ ...r, code }), onError: reject });
  });
  assert.ok(res.pid > 0);
  assert.strictEqual(res.code, 0);
  await new Promise((r) => setTimeout(r, 200));
  const content = fs.readFileSync(marker, 'utf8');
  assert.ok(content.includes('--user|Steve|--ver|1.0-test'), 'args = ' + content);
  fs.rmSync(d, { recursive: true, force: true });
});

test('版本隔离：saves 在实例目录时 versionInfo 与启动 cwd 指向实例目录', () => {
  const d = tmp('iso');
  const game = path.join(d, 'game');
  const inst = path.join(game, 'versions', '1.20.4');
  fs.mkdirSync(path.join(inst, 'saves', 'world1'), { recursive: true });
  fs.mkdirSync(path.join(inst, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(inst, 'mods', 'a.jar'), 'x');
  fs.writeFileSync(path.join(inst, 'mods', 'b.jar.disabled'), 'x');
  fs.mkdirSync(path.join(inst, 'resourcepacks'), { recursive: true });
  fs.writeFileSync(path.join(inst, 'saves', 'world1', 'level.dat'), 'x');
  const info = E.versionInfo(game, '1.20.4');
  assert.strictEqual(info.saves, 1);
  assert.strictEqual(info.mods, 1);
  assert.strictEqual(info.modsDisabled, 1);
  assert.strictEqual(info.resourcepacks, 0);
  assert.ok(info.lastPlayed > 0);
  fs.rmSync(d, { recursive: true, force: true });
});

test('崩溃自愈状态机（D4）：异常退出累计失败→安全模式，正常退出清零', () => {
  const d = tmp('state');
  let st = E.recordLaunchStart(d, '1.20.4');
  assert.strictEqual(st.safeMode, false);
  // 假设进程崩了（没调用 exit）：下一次 start 发现 pending → 失败 +1
  st = E.recordLaunchStart(d, '1.20.4');
  assert.strictEqual(st.failures, 1);
  assert.strictEqual(st.safeMode, true);
  st = E.recordLaunchExit(d, { code: 1, uptimeMs: 5000 });
  assert.strictEqual(st.safeMode, true);
  st = E.recordLaunchExit(d, { code: 0, uptimeMs: 60000 });
  assert.strictEqual(st.failures, 0);
  assert.strictEqual(st.safeMode, false);
  fs.rmSync(d, { recursive: true, force: true });
});

test('配置单源（U7）：导出/导入往返恒等，version 恒为 1.8.0，脏数据被归一', () => {
  const cfg = N.normalizeConfig({ account_name: 'Steve', game_dir: 'E:\\mc', memory_mb: 99999, language: 'xx', version: '1.5' });
  assert.strictEqual(cfg.version, '1.8.0');
  assert.strictEqual(cfg.memory_mb, 65536);
  assert.strictEqual(cfg.language, 'zh_CN');
  const round = N.importConfig(N.exportConfig(cfg));
  assert.deepStrictEqual(round, cfg);
  assert.throws(() => N.importConfig('{bad'), /合法 JSON/);
  assert.throws(() => N.importConfig('[1,2]'), /JSON 对象/);
  assert.throws(() => N.importConfig('{"a":1}'), /不是 GCL 配置/);
});

test('外观贴图：只收 PNG、自动设当前、可生成资源包 zip', () => {
  const d = tmp('looks');
  assert.throws(() => N.saveLook(d, 'skin', 'x.png', Buffer.from('not a png')), /不是 PNG/);
  // 最小合法 PNG 头 + IHDR（64×64）
  const png = Buffer.alloc(33);
  Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]).copy(png, 0);
  png.writeUInt32BE(13, 8); png.write('IHDR', 12, 'ascii'); png.writeUInt32BE(64, 16); png.writeUInt32BE(64, 20);
  const r = N.saveLook(d, 'skin', 'my_steve.png', png);
  assert.strictEqual(r.width, 64);
  assert.strictEqual(r.warn, '');
  const list = N.listLooks(d, 'skin');
  assert.strictEqual(list.length, 1);
  assert.ok(list[0].active);
  const pack = N.buildLookPack(d, path.join(d, 'out', 'GCL-look.zip'));
  const ents = E.readZip(fs.readFileSync(pack.path)).map((e) => e.name);
  assert.ok(ents.includes('pack.mcmeta'));
  assert.ok(ents.some((n) => n.endsWith('textures/entity/player/wide/my_steve.png')));
  fs.rmSync(d, { recursive: true, force: true });
});

test('网络层：镜像地址改写与不合法下载地址（不发真实网络请求）', () => {
  const m = N.mirrorUrls('https://libraries.minecraft.net/a/b.jar', true);
  assert.ok(m[0].startsWith('https://bmclapi2.bangbang93.com/maven/'));
  assert.strictEqual(m[1], 'https://libraries.minecraft.net/a/b.jar');
  assert.deepStrictEqual(N.mirrorUrls('https://example.com/x', true), ['https://example.com/x']);
  assert.ok(N.UA.startsWith('GCL/1.8.3'));
});

test('账号：未填 Client ID 直接报中文错，不外发请求', async () => {
  await assert.rejects(() => N.msDeviceCodeStart(''), /Client ID/);
});

test('期 F 复查：版本隔离时 assets_root 仍指游戏根（不是实例目录）', () => {
  const d = tmp('isoassets');
  const game = path.join(d, 'game');
  const vdir = path.join(game, 'versions', '1.0');
  fs.mkdirSync(vdir, { recursive: true });
  fs.writeFileSync(path.join(vdir, '1.0.jar'), '');
  fs.writeFileSync(path.join(vdir, '1.0.json'), JSON.stringify({ id: '1.0', mainClass: 'a.Main', assetIndex: { id: '17' }, arguments: { game: ['--assetsDir', '${assets_root}', '--gameDir', '${game_directory}'] } }));
  E.clearCaches();
  const iso = E.buildLaunchPlan({ gameDir: game, versionId: '1.0', javaPath: '/bin/java', playerName: 'S', isolation: true });
  assert.strictEqual(iso.runDir, vdir);
  assert.strictEqual(iso.assetsDir, path.join(game, 'assets'));
  const i = iso.args.indexOf('--assetsDir');
  assert.strictEqual(iso.args[i + 1], path.join(game, 'assets'));
  const j = iso.args.indexOf('--gameDir');
  assert.strictEqual(iso.args[j + 1], vdir);
  fs.rmSync(d, { recursive: true, force: true });
});

test('期 F 复查：系统目录的子路径也受删除保护（isExtraProtected 前缀）', () => {
  // 期 H：CI 在 windows-latest 跑，path.resolve('/etc/passwd') 在 Windows 会变成 <盘>:\etc\passwd，
  // 不是系统目录。按平台分别断言各自的系统目录（Linux 上断言 POSIX 路径，Windows 上断言 C:\Windows 等）。
  if (process.platform === 'win32') {
    assert.strictEqual(E.isExtraProtected('C:\\Windows\\System32'), true);
    assert.strictEqual(E.isExtraProtected('C:\\Windows\\System32\\drivers\\etc\\hosts'), true);
    assert.strictEqual(E.isExtraProtected('C:\\Program Files\\Common Files'), true);
    assert.strictEqual(E.isExtraProtected('C:\\Program Files (x86)\\Common Files'), true);
  } else {
    assert.strictEqual(E.isExtraProtected('/etc/passwd'), true);
    assert.strictEqual(E.isExtraProtected('/usr/local/share'), true);
    assert.strictEqual(E.isExtraProtected('/var/log'), true);
    assert.strictEqual(E.isExtraProtected('/users/me/game'), false);
  }
  assert.strictEqual(E.isExtraProtected(path.join(os.homedir(), 'minecraft')), false);
});


// ───────── 期 F 遗留②③④ 桌面端补齐（2026-12-26）─────────
const PATCH_DIR_T = path.join(__dirname, '..', '..', 'patches');

test('期 F 遗留④：补丁清单 Ed25519 验签（真清单通过；篡改/换钥/缺签名被拒）', () => {
  const m = JSON.parse(fs.readFileSync(path.join(PATCH_DIR_T, 'patch.json'), 'utf8'));
  assert.strictEqual(E.verifyPatchManifest(m), true);
  assert.strictEqual(E.verifyPatchManifest({ ...m, channel: 'beta' }), false);
  const p2 = JSON.parse(JSON.stringify(m)); p2.patches[0].files[0].size += 1;
  assert.strictEqual(E.verifyPatchManifest(p2), false);
  assert.strictEqual(E.verifyPatchManifest({ ...m, signature: undefined }), false);
  assert.strictEqual(E.verifyPatchManifest({ ...m, signature: 'sha1:AAAA' }), false);
  assert.strictEqual(E.verifyPatchManifest(m, Buffer.alloc(32, 7).toString('base64')), false);
  assert.strictEqual(E.verifyPatchManifest(null), false);
  assert.strictEqual(E.canonicalJson({ b: 1, a: [{ d: 2, c: 3 }] }), '{"a":[{"c":3,"d":2}],"b":1}');
});

test('期 F 遗留④：补丁安装逐文件校验、原子落位；被改文件拒装且无残留；启用参数进 JVM 参数', async () => {
  const m = JSON.parse(fs.readFileSync(path.join(PATCH_DIR_T, 'patch.json'), 'utf8'));
  const id = 'jvm-ipv4-prefer';
  const patch = m.patches.find((p) => p.id === id);
  assert.ok(patch && patch.files.length >= 1);
  const realFetch = global.fetch;
  const cfg = tmp('patch');
  let corrupt = null;
  global.fetch = async (url) => {
    for (const p of m.patches) for (const f of p.files) if (String(url) === f.url) {
      const b = Buffer.from(fs.readFileSync(path.join(PATCH_DIR_T, 'files', p.id, f.path)));
      if (corrupt === f.url) b[0] ^= 0xff;
      return { ok: true, status: 200, arrayBuffer: async () => b.buffer.slice(b.byteOffset, b.byteOffset + b.length) };
    }
    return { ok: false, status: 404, arrayBuffer: async () => new ArrayBuffer(0) };
  };
  try {
    corrupt = patch.files[patch.files.length - 1].url;
    await assert.rejects(() => N.installPatch(cfg, m, id), /SHA-256/);
    assert.deepStrictEqual(E.loadPatchState(cfg), {});
    assert.deepStrictEqual(fs.readdirSync(path.join(cfg, 'patches')).filter((n) => n.startsWith('.tmp-')), []);
    corrupt = null;
    const st = await N.installPatch(cfg, m, id);
    assert.strictEqual(st.version, patch.version);
    assert.ok(fs.existsSync(path.join(cfg, 'patches', `${id}@${patch.version}`, patch.files[0].path)));
    assert.deepStrictEqual(E.enabledPatchJvmArgs(cfg), ['-Djava.net.preferIPv4Stack=true']);
    N.setPatchEnabled(cfg, id, false);
    assert.deepStrictEqual(E.enabledPatchJvmArgs(cfg), []);
    N.setPatchEnabled(cfg, id, true);
    await assert.rejects(() => N.installPatch(cfg, { ...m, channel: 'x' }, 'zh-strings-overlay'), /签名/);
    await assert.rejects(() => N.installPatch(cfg, m, 'no-such-patch'), /没有补丁/);
    N.uninstallPatch(cfg, id);
    assert.deepStrictEqual(E.loadPatchState(cfg), {});
    assert.ok(!fs.existsSync(path.join(cfg, 'patches', `${id}@${patch.version}`)));
  } finally { global.fetch = realFetch; fs.rmSync(cfg, { recursive: true, force: true }); }
});

test('期 F 遗留②：外置登录账号自动注入 -javaagent 与 yggdrasil.prefetched，离线账号不注入', () => {
  const d = tmp('authlib');
  const game = path.join(d, 'game'); const ver = path.join(game, 'versions', '26.2');
  fs.mkdirSync(ver, { recursive: true });
  fs.writeFileSync(path.join(ver, '26.2.json'), JSON.stringify({ id: '26.2', mainClass: 'net.minecraft.Main', type: 'release', assets: '26', libraries: [] }));
  fs.writeFileSync(path.join(ver, '26.2.jar'), '');
  const jar = path.join(d, 'authlib-injector.jar');
  const acct = { type: 'authlib', name: 'Alex', uuid: '00000000-0000-3000-8000-000000000001', accessToken: 'tok', apiRoot: 'https://skin.example.com/api/yggdrasil' };
  const opts = { gameDir: game, versionId: '26.2', javaPath: '/bin/java', account: acct, authlib: { jarPath: jar, apiRoot: acct.apiRoot, prefetched: 'QUJD' } };
  E.clearCaches();
  const plan = E.buildLaunchPlan(opts);
  const iAgent = plan.args.indexOf(`-javaagent:${jar}=${acct.apiRoot}`);
  const iPref = plan.args.indexOf('-Dauthlibinjector.yggdrasil.prefetched=QUJD');
  assert.ok(iAgent > 0, 'args = ' + plan.args.join(' '));
  assert.ok(iPref > 0);
  assert.ok(iAgent < plan.args.indexOf('net.minecraft.Main') && iPref < plan.args.indexOf('net.minecraft.Main'));
  assert.throws(() => E.buildLaunchPlan({ ...opts, authlib: null }), /外置登录/);
  const off = E.buildLaunchPlan({ ...opts, account: { type: 'offline', name: 'Alex' }, authlib: null });
  assert.ok(!off.args.some((a) => a.startsWith('-javaagent:')));
  const p2 = E.buildLaunchPlan({ ...opts, authlib: { ...opts.authlib, prefetched: 'WFla' } });
  assert.ok(p2.args.includes('-Dauthlibinjector.yggdrasil.prefetched=WFla'));
  fs.rmSync(d, { recursive: true, force: true });
});

test('期 F 遗留③：永远用最新版本存档——未就绪项判定、zip 备份、迁移与失败回滚', () => {
  const d = tmp('migrate');
  const from = path.join(d, 'from'), dst = path.join(d, 'dst'), bak = path.join(d, 'backups');
  fs.mkdirSync(path.join(from, 'saves', 'World1'), { recursive: true });
  fs.writeFileSync(path.join(from, 'saves', 'World1', 'level.dat'), 'L1');
  fs.mkdirSync(path.join(from, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(from, 'mods', 'mod-26.2.jar'), 'new');
  fs.writeFileSync(path.join(from, 'mods', 'old-mod-26.1.jar'), 'old');
  fs.writeFileSync(path.join(from, 'mods', '.hidden'), 'h');
  assert.deepStrictEqual(E.pendingMigrationItems(from, '26.2'), ['saves/World1', 'mods/old-mod-26.1.jar']);
  assert.deepStrictEqual(E.pendingMigrationItems(from, '26.3'), ['saves/World1', 'mods/mod-26.2.jar', 'mods/old-mod-26.1.jar']);
  assert.ok(E.compareMcVersion('26.3', '26.2') > 0);
  assert.strictEqual(E.compareMcVersion('26.2', '26.2'), 0);
  assert.ok(E.compareMcVersion('26.1.2', '26.2') < 0);
  assert.strictEqual(E.mcVersionOfInstance('fabric-loader-0.18.4-26.2'), '26.2');
  fs.mkdirSync(path.join(dst, 'saves', 'OldWorld'), { recursive: true });
  fs.writeFileSync(path.join(dst, 'saves', 'OldWorld', 'level.dat'), 'OLD');
  const r = E.migrateSaves(from, dst, bak);
  assert.strictEqual(r.ok, true);
  assert.ok(fs.existsSync(r.backup));
  assert.strictEqual(fs.readFileSync(path.join(dst, 'saves', 'World1', 'level.dat'), 'utf8'), 'L1');
  assert.strictEqual(fs.readFileSync(path.join(dst, 'mods', 'old-mod-26.1.jar'), 'utf8'), 'old');
  const ze = E.readZip(fs.readFileSync(r.backup)).map((e) => e.name).sort();
  assert.deepStrictEqual(ze, ['mods/.hidden', 'mods/mod-26.2.jar', 'mods/old-mod-26.1.jar', 'saves/World1/level.dat']);
  assert.ok(!fs.readdirSync(dst).some((n) => n.includes('.gclbak-')));
  // 失败回滚：复制第二类（mods）时写文件失败 → 已复制的 saves 清掉、原 saves 从备份位还原、无半成品残留
  const from2 = path.join(d, 'from2'); const dst2 = path.join(d, 'dst2');
  fs.mkdirSync(path.join(from2, 'saves'), { recursive: true });
  fs.writeFileSync(path.join(from2, 'saves', 'x.txt'), 'X');
  fs.mkdirSync(path.join(from2, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(from2, 'mods', 'boom.jar'), 'B');
  fs.mkdirSync(path.join(dst2, 'saves'), { recursive: true });
  fs.writeFileSync(path.join(dst2, 'saves', 'keep.txt'), 'K');
  const realCopy = fs.copyFileSync;
  fs.copyFileSync = (src, dstf, ...rest) => { if (String(dstf).startsWith(dst2) && String(dstf).includes('mods')) throw new Error('模拟磁盘写入失败'); return realCopy(src, dstf, ...rest); };
  let r2;
  try { r2 = E.migrateSaves(from2, dst2, path.join(d, 'bak2')); } finally { fs.copyFileSync = realCopy; }
  assert.strictEqual(r2.ok, false);
  assert.match(r2.error, /模拟磁盘写入失败/);
  assert.strictEqual(fs.readFileSync(path.join(dst2, 'saves', 'keep.txt'), 'utf8'), 'K');
  assert.ok(!fs.existsSync(path.join(dst2, 'mods')));
  assert.ok(!fs.readdirSync(dst2).some((n) => n.includes('.gclbak-')));
  // 备份阶段失败：直接返回 ok=false，不发生产物
  const from3 = path.join(d, 'from3'); fs.mkdirSync(path.join(from3, 'saves'), { recursive: true }); fs.writeFileSync(path.join(from3, 'saves', 'a.txt'), 'A');
  const blocker = path.join(d, 'blocker'); fs.writeFileSync(blocker, 'f');
  const r3 = E.migrateSaves(from3, path.join(d, 'dst3'), path.join(blocker, 'bak'));
  assert.strictEqual(r3.ok, false);
  assert.match(r3.error, /备份失败/);
  fs.rmSync(d, { recursive: true, force: true });
});
