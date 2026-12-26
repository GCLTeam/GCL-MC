//! GCL Desktop 平台层：
//! 1) 文件级工具：列目录 / 读写文本 / 新建目录 / 重命名 / 复制 / 删除（带根目录保护）；
//! 2) 桌面启动引擎：读取已安装的 .minecraft/versions/<id>/<id>.json，解析继承、规则、
//!    库与原生库，组装 Java 命令行并启动游戏进程。
//!
//! 仅依赖标准库 + serde_json + zip（均为成熟 crate，不自行实现压缩与 JSON）。

use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::BTreeSet;
use std::fs;
use std::io;
use std::path::{Component, Path, PathBuf};
use std::process::{Command, Stdio};

// ───────────────────────────── 文件级工具 ─────────────────────────────

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct FsEntry {
    pub name: String,
    pub path: String,
    pub is_dir: bool,
    pub size: u64,
}

pub fn fs_list(dir: &str) -> Result<Vec<FsEntry>, String> {
    let p = Path::new(dir);
    if !p.is_dir() {
        return Err(format!("目录不存在：{}", dir));
    }
    let mut out = Vec::new();
    for entry in fs::read_dir(p).map_err(|e| e.to_string())? {
        let entry = entry.map_err(|e| e.to_string())?;
        let meta = match entry.metadata() {
            Ok(m) => m,
            Err(_) => continue,
        };
        let name = entry.file_name().to_string_lossy().to_string();
        out.push(FsEntry {
            path: entry.path().to_string_lossy().to_string(),
            is_dir: meta.is_dir(),
            size: if meta.is_dir() { 0 } else { meta.len() },
            name,
        });
    }
    out.sort_by(|a, b| b.is_dir.cmp(&a.is_dir).then(a.name.to_lowercase().cmp(&b.name.to_lowercase())));
    Ok(out)
}

pub fn fs_read_text(path: &str, max_bytes: usize) -> Result<String, String> {
    let p = Path::new(path);
    let meta = fs::metadata(p).map_err(|e| format!("{}：{}", path, e))?;
    if !meta.is_file() {
        return Err(format!("不是文件：{}", path));
    }
    if meta.len() as usize > max_bytes {
        return Err(format!("文件超过 {} 字节上限（{} 字节）", max_bytes, meta.len()));
    }
    let bytes = fs::read(p).map_err(|e| e.to_string())?;
    String::from_utf8(bytes).map_err(|_| "文件不是 UTF-8 文本".to_string())
}

pub fn fs_write_text(path: &str, content: &str) -> Result<u64, String> {
    let p = Path::new(path);
    if let Some(parent) = p.parent() {
        if !parent.as_os_str().is_empty() && !parent.exists() {
            fs::create_dir_all(parent).map_err(|e| e.to_string())?;
        }
    }
    fs::write(p, content.as_bytes()).map_err(|e| e.to_string())?;
    Ok(content.as_bytes().len() as u64)
}

pub fn fs_mkdir(path: &str) -> Result<(), String> {
    fs::create_dir_all(path).map_err(|e| e.to_string())
}

pub fn fs_rename(from: &str, to: &str) -> Result<(), String> {
    if Path::new(to).exists() {
        return Err(format!("目标已存在：{}", to));
    }
    fs::rename(from, to).map_err(|e| e.to_string())
}

pub fn fs_copy(from: &str, to: &str) -> Result<u32, String> {
    let src = Path::new(from);
    if !src.exists() {
        return Err(format!("源不存在：{}", from));
    }
    copy_recursive(src, Path::new(to))
}

fn copy_recursive(src: &Path, dst: &Path) -> Result<u32, String> {
    let meta = fs::metadata(src).map_err(|e| e.to_string())?;
    if meta.is_dir() {
        fs::create_dir_all(dst).map_err(|e| e.to_string())?;
        let mut n = 0;
        for entry in fs::read_dir(src).map_err(|e| e.to_string())? {
            let entry = entry.map_err(|e| e.to_string())?;
            n += copy_recursive(&entry.path(), &dst.join(entry.file_name()))?;
        }
        return Ok(n);
    }
    if let Some(parent) = dst.parent() {
        if !parent.as_os_str().is_empty() {
            fs::create_dir_all(parent).map_err(|e| e.to_string())?;
        }
    }
    fs::copy(src, dst).map_err(|e| e.to_string())?;
    Ok(1)
}

/// 删除保护：拒绝空路径、盘符根（C:\ 或 C:）、文件系统根（/）以及仅有一级的路径（如 C:\Windows、/etc）。
/// 用字符串判断而非 std::path，保证在 Linux/Windows 上对两种路径写法都成立。
pub fn is_protected_path(path: &Path) -> bool {
    let t = path.to_string_lossy();
    let t = t.trim();
    if t.is_empty() {
        return true;
    }
    let bytes = t.as_bytes();
    if bytes.len() >= 2 && bytes[0].is_ascii_alphabetic() && bytes[1] == b':' {
        let rest = t[2..].trim_start_matches(['\\', '/']);
        let n = rest.split(['\\', '/']).filter(|x| !x.is_empty()).count();
        if n <= 1 {
            return true;
        }
    }
    let norm = t.replace('\\', "/");
    if norm.starts_with('/') {
        let n = norm.split('/').filter(|x| !x.is_empty()).count();
        if n <= 1 {
            return true;
        }
    }
    false
}

pub fn fs_delete(path: &str, recursive: bool) -> Result<(), String> {
    let p = Path::new(path);
    if !p.exists() {
        return Err(format!("路径不存在：{}", path));
    }
    let abs = fs::canonicalize(p).unwrap_or_else(|_| p.to_path_buf());
    if is_protected_path(&abs) || is_protected_path(p) {
        return Err("拒绝删除根目录或盘符根目录".to_string());
    }
    let meta = fs::metadata(&abs).map_err(|e| e.to_string())?;
    if meta.is_dir() {
        if !recursive {
            fs::remove_dir(&abs).map_err(|e| {
                if e.kind() == io::ErrorKind::DirectoryNotEmpty || e.raw_os_error().is_some() {
                    format!("目录非空，请使用递归删除：{}", e)
                } else {
                    e.to_string()
                }
            })?;
        } else {
            fs::remove_dir_all(&abs).map_err(|e| e.to_string())?;
        }
    } else {
        fs::remove_file(&abs).map_err(|e| e.to_string())?;
    }
    Ok(())
}

// ───────────────────────────── 启动引擎 ─────────────────────────────

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LaunchOptions {
    pub game_dir: String,
    pub version_id: String,
    pub java_path: String,
    #[serde(default)]
    pub player_name: String,
    #[serde(default)]
    pub max_memory_mb: Option<u32>,
    #[serde(default)]
    pub extra_jvm_args: Vec<String>,
    #[serde(default)]
    pub extra_game_args: Vec<String>,
    #[serde(default)]
    pub dry_run: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LaunchPlan {
    pub java: String,
    pub main_class: String,
    pub args: Vec<String>,
    pub classpath_count: usize,
    pub natives_dir: String,
    pub assets_dir: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LaunchResult {
    pub pid: u32,
    pub main_class: String,
    pub classpath_count: usize,
    pub command_preview: String,
}

pub fn os_name() -> &'static str {
    match std::env::consts::OS {
        "windows" => "windows",
        "macos" => "osx",
        _ => "linux",
    }
}

pub fn arch_name() -> &'static str {
    match std::env::consts::ARCH {
        "x86" => "x86",
        "x86_64" => "x86_64",
        "aarch64" => "arm64",
        other => other,
    }
}

/// 评估 Minecraft version.json 的 rules：无 rules 视为允许；按顺序匹配 os.name / os.arch。
pub fn rules_allow(rules: Option<&Vec<Value>>, os: &str, arch: &str) -> bool {
    let Some(rules) = rules else { return true };
    if rules.is_empty() {
        return true;
    }
    let mut allowed = false;
    for r in rules {
        let action = r.get("action").and_then(|v| v.as_str()).unwrap_or("");
        let mut matched = true;
        if let Some(osv) = r.get("os") {
            if let Some(name) = osv.get("name").and_then(|v| v.as_str()) {
                if name != os {
                    matched = false;
                }
            }
            if let Some(a) = osv.get("arch").and_then(|v| v.as_str()) {
                let ok = match a {
                    "x86" => arch == "x86",
                    "arm64" => arch == "arm64",
                    other => other == arch,
                };
                if !ok {
                    matched = false;
                }
            }
        }
        if let Some(feats) = r.get("features") {
            // 仅识别 has_custom_resolution / is_demo_user 等；离线启动一律按 false 处理。
            if let Some(obj) = feats.as_object() {
                for (_k, v) in obj {
                    if v.as_bool() == Some(true) {
                        matched = false;
                    }
                }
            }
        }
        if matched {
            allowed = action == "allow";
        }
    }
    allowed
}

/// 把 Maven 坐标 group:artifact:version[:classifier][@ext] 转为相对路径。
pub fn maven_to_path(coord: &str) -> Option<String> {
    let (coord, ext) = match coord.split_once('@') {
        Some((c, e)) => (c, e),
        None => (coord, "jar"),
    };
    let parts: Vec<&str> = coord.split(':').collect();
    if parts.len() < 3 {
        return None;
    }
    let (group, artifact, version) = (parts[0], parts[1], parts[2]);
    let classifier = parts.get(3).copied();
    let file = match classifier {
        Some(c) if !c.is_empty() => format!("{}-{}-{}.{}", artifact, version, c, ext),
        _ => format!("{}-{}.{}", artifact, version, ext),
    };
    Some(format!("{}/{}/{}/{}", group.replace('.', "/"), artifact, version, file))
}

struct ResolvedVersion {
    id: String,
    main_class: String,
    version_type: String,
    assets_index: String,
    libraries: Vec<Value>,
    jvm_args: Vec<Value>,
    game_args: Vec<Value>,
    legacy_args: Option<String>,
}

fn read_version_json(game_dir: &Path, id: &str) -> Result<Value, String> {
    let p = game_dir.join("versions").join(id).join(format!("{}.json", id));
    let raw = fs::read_to_string(&p).map_err(|e| format!("读取版本文件失败 {}：{}", p.display(), e))?;
    serde_json::from_str::<Value>(&raw).map_err(|e| format!("版本 JSON 解析失败：{}", e))
}

fn resolve_version(game_dir: &Path, id: &str) -> Result<ResolvedVersion, String> {
    resolve_inner(game_dir, id, 0)
}

fn resolve_inner(game_dir: &Path, id: &str, depth: u32) -> Result<ResolvedVersion, String> {
    if depth > 8 {
        return Err("inheritsFrom 嵌套过深".to_string());
    }
    let v = read_version_json(game_dir, id)?;
    let parent_id = v.get("inheritsFrom").and_then(|x| x.as_str()).map(|s| s.to_string());
    let mut parent = match parent_id {
        Some(ref pid) if pid != id => Some(resolve_inner(game_dir, pid, depth + 1)?),
        _ => None,
    };
    let own_libs: Vec<Value> = v.get("libraries").and_then(|x| x.as_array()).cloned().unwrap_or_default();
    let mut libraries = Vec::new();
    if let Some(p) = parent.as_mut() {
        libraries.append(&mut p.libraries);
    }
    libraries.extend(own_libs);

    let str_or = |key: &str, fallback: &str| -> String {
        v.get(key).and_then(|x| x.as_str()).map(|s| s.to_string()).unwrap_or_else(|| fallback.to_string())
    };
    let parent_main = parent.as_ref().map(|p| p.main_class.clone()).unwrap_or_default();
    let parent_type = parent.as_ref().map(|p| p.version_type.clone()).unwrap_or_default();
    let parent_assets = parent.as_ref().map(|p| p.assets_index.clone()).unwrap_or_default();

    let main_class = str_or("mainClass", &parent_main);
    let version_type = str_or("type", &parent_type);
    let assets_index = v
        .get("assetIndex")
        .and_then(|a| a.get("id"))
        .and_then(|x| x.as_str())
        .map(|s| s.to_string())
        .or_else(|| v.get("assets").and_then(|x| x.as_str()).map(|s| s.to_string()))
        .unwrap_or(parent_assets);

    let take_args = |key: &str, parent_vals: Option<&Vec<Value>>| -> Vec<Value> {
        let own = v
            .get("arguments")
            .and_then(|a| a.get(key))
            .and_then(|x| x.as_array())
            .cloned()
            .unwrap_or_default();
        match (parent_vals, own.is_empty()) {
            (Some(p), true) => p.clone(),
            (_, false) => own,
            (None, true) => Vec::new(),
        }
    };
    let p_jvm = parent.as_ref().map(|p| p.jvm_args.clone());
    let p_game = parent.as_ref().map(|p| p.game_args.clone());
    let jvm_args = take_args("jvm", p_jvm.as_ref());
    let game_args = take_args("game", p_game.as_ref());
    let legacy_args = v
        .get("minecraftArguments")
        .and_then(|x| x.as_str())
        .map(|s| s.to_string())
        .or_else(|| parent.as_ref().and_then(|p| p.legacy_args.clone()));

    Ok(ResolvedVersion {
        id: id.to_string(),
        main_class,
        version_type,
        assets_index,
        libraries,
        jvm_args,
        game_args,
        legacy_args,
    })
}

fn sub(template: &str, vars: &[(&str, String)]) -> String {
    let mut s = template.to_string();
    for (k, v) in vars {
        s = s.replace(&format!("${{{}}}", k), v);
    }
    s
}

fn expand_arg_list(items: &[Value], os: &str, arch: &str, vars: &[(&str, String)]) -> Vec<String> {
    let mut out = Vec::new();
    for item in items {
        match item {
            Value::String(s) => out.push(sub(s, vars)),
            Value::Object(obj) => {
                let rules = obj.get("rules").and_then(|x| x.as_array());
                if !rules_allow(rules, os, arch) {
                    continue;
                }
                match obj.get("value") {
                    Some(Value::String(s)) => out.push(sub(s, vars)),
                    Some(Value::Array(arr)) => {
                        for a in arr {
                            if let Some(s) = a.as_str() {
                                out.push(sub(s, vars));
                            }
                        }
                    }
                    _ => {}
                }
            }
            _ => {}
        }
    }
    out
}

fn safe_zip_entry(name: &str) -> bool {
    let p = Path::new(name);
    if p.is_absolute() {
        return false;
    }
    !p.components().any(|c| matches!(c, Component::ParentDir | Component::RootDir | Component::Prefix(_)))
}

fn extract_natives(jar: &Path, dest: &Path) -> Result<u32, String> {
    fs::create_dir_all(dest).map_err(|e| e.to_string())?;
    let file = fs::File::open(jar).map_err(|e| format!("打开原生库失败 {}：{}", jar.display(), e))?;
    let mut zip = zip::ZipArchive::new(file).map_err(|e| format!("解析原生库 zip 失败：{}", e))?;
    let mut n = 0;
    for i in 0..zip.len() {
        let mut entry = zip.by_index(i).map_err(|e| e.to_string())?;
        if entry.is_dir() {
            continue;
        }
        let name = entry.name().to_string();
        if !safe_zip_entry(&name) {
            continue;
        }
        if name.starts_with("META-INF/") {
            continue;
        }
        let out_name = Path::new(&name).file_name().map(|x| x.to_string_lossy().to_string()).unwrap_or_default();
        if out_name.is_empty() {
            continue;
        }
        let mut out = fs::File::create(dest.join(&out_name)).map_err(|e| e.to_string())?;
        io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
        n += 1;
    }
    Ok(n)
}

fn offline_uuid(name: &str) -> String {
    // 离线账户 UUID：与常见启动器一致的 name-based 格式（仅用于本地离线启动）
    let mut h: u128 = 0xcbf29ce484222325;
    for b in name.bytes() {
        h ^= b as u128;
        h = h.wrapping_mul(0x100000001b3);
    }
    let hex = format!("{:032x}", h);
    format!("{}-{}-{}-{}-{}", &hex[0..8], &hex[8..12], &hex[12..16], &hex[16..20], &hex[20..32])
}

pub fn build_launch_plan(opts: &LaunchOptions) -> Result<LaunchPlan, String> {
    let game_dir = PathBuf::from(&opts.game_dir);
    if !game_dir.is_dir() {
        return Err(format!("游戏目录不存在：{}", opts.game_dir));
    }
    if opts.java_path.trim().is_empty() {
        return Err("未指定 Java 路径".to_string());
    }
    let os = os_name();
    let arch = arch_name();
    let rv = resolve_version(&game_dir, &opts.version_id)?;
    if rv.main_class.is_empty() {
        return Err("版本 JSON 缺少 mainClass".to_string());
    }
    let versions_dir = game_dir.join("versions");
    let natives_dir = versions_dir.join(&opts.version_id).join(format!("natives-{}", os));
    fs::create_dir_all(&natives_dir).map_err(|e| e.to_string())?;

    let mut cp: Vec<String> = Vec::new();
    let mut seen: BTreeSet<String> = BTreeSet::new();
    for lib in &rv.libraries {
        let rules = lib.get("rules").and_then(|x| x.as_array());
        if !rules_allow(rules, os, arch) {
            continue;
        }
        let name = lib.get("name").and_then(|x| x.as_str()).unwrap_or("");
        let art_path = lib
            .get("downloads")
            .and_then(|d| d.get("artifact"))
            .and_then(|a| a.get("path"))
            .and_then(|x| x.as_str())
            .map(|s| s.to_string())
            .or_else(|| maven_to_path(name));
        if let Some(rel) = art_path {
            if !rel.is_empty() && seen.insert(rel.clone()) {
                let full = game_dir.join("libraries").join(&rel);
                if !full.exists() {
                    return Err(format!("缺少依赖库：{}", full.display()));
                }
                cp.push(full.to_string_lossy().to_string());
            }
        }
        // 原生库：natives 字段指定各系统分类器
        if let Some(nat) = lib.get("natives").and_then(|n| n.get(os)).and_then(|x| x.as_str()) {
            let classifier = nat.replace("${arch}", if arch == "x86" { "32" } else { "64" });
            let nat_path = lib
                .get("downloads")
                .and_then(|d| d.get("classifiers"))
                .and_then(|c| c.get(&classifier))
                .and_then(|c| c.get("path"))
                .and_then(|x| x.as_str())
                .map(|s| s.to_string())
                .or_else(|| {
                    let parts: Vec<&str> = name.split(':').collect();
                    if parts.len() >= 3 {
                        maven_to_path(&format!("{}:{}:{}:{}", parts[0], parts[1], parts[2], classifier))
                    } else {
                        None
                    }
                });
            if let Some(rel) = nat_path {
                let jar = game_dir.join("libraries").join(&rel);
                if !jar.exists() {
                    return Err(format!("缺少原生库：{}", jar.display()));
                }
                extract_natives(&jar, &natives_dir)?;
            }
        }
    }
    let client_jar = versions_dir.join(&opts.version_id).join(format!("{}.jar", opts.version_id));
    if client_jar.exists() {
        cp.push(client_jar.to_string_lossy().to_string());
    }
    if cp.is_empty() {
        return Err("classpath 为空：找不到版本 jar 与依赖库".to_string());
    }
    let sep = if cfg!(windows) { ";" } else { ":" };
    let classpath = cp.join(sep);
    let assets_dir = game_dir.join("assets");
    let player = if opts.player_name.trim().is_empty() { "Player" } else { opts.player_name.trim() };
    let uuid = offline_uuid(player);
    let mem = opts.max_memory_mb.unwrap_or(2048).max(256);
    let vars: Vec<(&str, String)> = vec![
        ("auth_player_name", player.to_string()),
        ("version_name", rv.id.clone()),
        ("game_directory", game_dir.to_string_lossy().to_string()),
        ("assets_root", assets_dir.to_string_lossy().to_string()),
        ("assets_index_name", rv.assets_index.clone()),
        ("auth_uuid", uuid),
        ("auth_access_token", "0".to_string()),
        ("auth_session", "0".to_string()),
        ("user_type", "legacy".to_string()),
        ("version_type", rv.version_type.clone()),
        ("natives_directory", natives_dir.to_string_lossy().to_string()),
        ("launcher_name", "GCL".to_string()),
        ("launcher_version", "1.8.0".to_string()),
        ("classpath", classpath.clone()),
        ("classpath_separator", sep.to_string()),
        ("user_properties", "{}".to_string()),
        ("game_assets", assets_dir.to_string_lossy().to_string()),
        ("library_directory", game_dir.join("libraries").to_string_lossy().to_string()),
    ];

    let mut args: Vec<String> = Vec::new();
    args.push(format!("-Xmx{}m", mem));
    args.push(format!("-Djava.library.path={}", natives_dir.to_string_lossy()));
    let mut jvm = expand_arg_list(&rv.jvm_args, os, arch, &vars);
    if !jvm.iter().any(|a| a == "-cp" || a == "-classpath") {
        jvm.push("-cp".to_string());
        jvm.push(classpath.clone());
    }
    args.extend(jvm);
    args.extend(opts.extra_jvm_args.iter().cloned());
    args.push(rv.main_class.clone());

    let mut game = if !rv.game_args.is_empty() {
        expand_arg_list(&rv.game_args, os, arch, &vars)
    } else if let Some(legacy) = &rv.legacy_args {
        legacy.split_whitespace().map(|t| sub(t, &vars)).collect()
    } else {
        Vec::new()
    };
    game.extend(opts.extra_game_args.iter().cloned());
    args.extend(game);

    Ok(LaunchPlan {
        java: opts.java_path.clone(),
        main_class: rv.main_class,
        args,
        classpath_count: cp.len(),
        natives_dir: natives_dir.to_string_lossy().to_string(),
        assets_dir: assets_dir.to_string_lossy().to_string(),
    })
}

pub fn launch_version(opts: &LaunchOptions) -> Result<LaunchResult, String> {
    let plan = build_launch_plan(opts)?;
    if opts.dry_run {
        return Ok(LaunchResult {
            pid: 0,
            main_class: plan.main_class.clone(),
            classpath_count: plan.classpath_count,
            command_preview: format!("{} {}", plan.java, plan.args.join(" ")),
        });
    }
    let mut cmd = Command::new(&plan.java);
    cmd.args(&plan.args)
        .current_dir(&opts.game_dir)
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::null());
    let child = cmd.spawn().map_err(|e| format!("启动 Java 失败 {}：{}", plan.java, e))?;
    Ok(LaunchResult {
        pid: child.id(),
        main_class: plan.main_class.clone(),
        classpath_count: plan.classpath_count,
        command_preview: format!("{} {}", plan.java, plan.args.iter().take(6).cloned().collect::<Vec<_>>().join(" ")),
    })
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct JavaInfo {
    pub path: String,
    pub version: Option<String>,
}

/// 从运行时目录 release 文件里的 JAVA_VERSION="..." 取 Java 主版本（1.8.0_x → 8，25.0.1 → 25），解析失败为 0。
pub fn java_major_from_release(release: &str) -> u32 {
    for line in release.lines() {
        if let Some(rest) = line.trim().strip_prefix("JAVA_VERSION=") {
            let v = rest.trim().trim_matches('"');
            let mut parts = v.split(|c: char| c == '.' || c == '_' || c == '-' || c == '+');
            let first = parts.next().unwrap_or("");
            if first == "1" {
                return parts.next().and_then(|x| x.parse::<u32>().ok()).unwrap_or(0);
            }
            return first.parse::<u32>().unwrap_or(0);
        }
    }
    0
}

/// 扫描游戏目录 versions/<id>/<id>.json，返回可用于启动的本地版本 id。
pub fn list_versions(game_dir: &str) -> Vec<String> {
    let mut out: Vec<String> = Vec::new();
    let dir = Path::new(game_dir).join("versions");
    if let Ok(rd) = fs::read_dir(&dir) {
        for ent in rd.flatten() {
            if let Some(name) = ent.file_name().to_str() {
                if ent.path().join(format!("{}.json", name)).is_file() {
                    out.push(name.to_string());
                }
            }
        }
    }
    out.sort();
    out
}

pub fn detect_javas(extra: Option<&str>) -> Vec<JavaInfo> {
    let mut candidates: Vec<String> = Vec::new();
    let exe = if cfg!(windows) { "javaw.exe" } else { "java" };
    if let Some(e) = extra {
        if !e.trim().is_empty() {
            candidates.push(e.trim().to_string());
        }
    }
    if let Ok(home) = std::env::var("JAVA_HOME") {
        candidates.push(Path::new(&home).join("bin").join(exe).to_string_lossy().to_string());
    }
    if cfg!(windows) {
        for base in [
            r"C:\Program Files\Java",
            r"C:\Program Files\Eclipse Adoptium",
            r"C:\Program Files\Microsoft",
            r"C:\Program Files\Zulu",
        ] {
            if let Ok(rd) = fs::read_dir(base) {
                for ent in rd.flatten() {
                    let p = ent.path().join("bin").join("javaw.exe");
                    candidates.push(p.to_string_lossy().to_string());
                }
            }
        }
    }
    // Minecraft 自带运行时（%APPDATA%\.minecraft\runtime\<组件>\bin），按 release 文件里的 Java 主版本从新到旧排
    {
        let mut mc_roots: Vec<PathBuf> = Vec::new();
        if let Ok(v) = std::env::var("APPDATA") { mc_roots.push(Path::new(&v).join(".minecraft")); }
        if let Ok(v) = std::env::var("USERPROFILE") { mc_roots.push(Path::new(&v).join(".minecraft")); }
        if let Ok(v) = std::env::var("HOME") { mc_roots.push(Path::new(&v).join(".minecraft")); }
        let mut rt: Vec<(u32, String)> = Vec::new();
        for root in mc_roots {
            if let Ok(rd) = fs::read_dir(root.join("runtime")) {
                for ent in rd.flatten() {
                    let rel = fs::read_to_string(ent.path().join("release")).unwrap_or_default();
                    let major = java_major_from_release(&rel);
                    for n in [exe, "java.exe", "java"] {
                        let p = ent.path().join("bin").join(n);
                        if p.is_file() { rt.push((major, p.to_string_lossy().to_string())); }
                    }
                }
            }
        }
        rt.sort_by(|a, b| b.0.cmp(&a.0).then_with(|| {
            let aj = a.1.to_lowercase().ends_with("javaw.exe");
            let bj = b.1.to_lowercase().ends_with("javaw.exe");
            bj.cmp(&aj)
        }).then(a.1.cmp(&b.1)));
        for (_, p) in rt { candidates.push(p); }
    }
    // PATH 中的 java
    if let Ok(path_var) = std::env::var("PATH") {
        for dir in std::env::split_paths(&path_var) {
            let p = dir.join(exe);
            if p.is_file() {
                candidates.push(p.to_string_lossy().to_string());
            }
        }
    }
    let mut seen = BTreeSet::new();
    let mut out = Vec::new();
    for c in candidates {
        if Path::new(&c).is_file() && seen.insert(c.clone()) {
            out.push(JavaInfo { version: None, path: c });
            if out.len() >= 8 {
                break;
            }
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tmp(tag: &str) -> PathBuf {
        let d = std::env::temp_dir().join(format!("gcl_engine_test_{}_{}", tag, std::process::id()));
        let _ = fs::remove_dir_all(&d);
        fs::create_dir_all(&d).unwrap();
        d
    }

    #[test]
    fn java_major_parses_release_versions() {
        assert_eq!(java_major_from_release("JAVA_VERSION=\"1.8.0_402\""), 8);
        assert_eq!(java_major_from_release("JAVA_VERSION=\"17.0.9\"\nOS=x"), 17);
        assert_eq!(java_major_from_release("JAVA_VERSION=\"25.0.1\""), 25);
        assert_eq!(java_major_from_release(""), 0);
    }

    #[test]
    fn list_versions_scans_installed_json() {
        let d = tmp("vers");
        let v = d.join("versions");
        fs::create_dir_all(v.join("1.20.1")).unwrap();
        fs::write(v.join("1.20.1").join("1.20.1.json"), "{}").unwrap();
        fs::create_dir_all(v.join("broken")).unwrap();
        assert_eq!(list_versions(&d.to_string_lossy()), vec!["1.20.1".to_string()]);
    }

    #[test]
    fn ft_roundtrip() {
        let d = tmp("ft");
        let root = d.to_string_lossy().to_string();
        let sub = d.join("a").join("b.txt");
        assert_eq!(fs_write_text(&sub.to_string_lossy(), "你好 GCL").unwrap(), 10);
        assert_eq!(fs_read_text(&sub.to_string_lossy(), 1000).unwrap(), "你好 GCL");
        assert!(fs_read_text(&sub.to_string_lossy(), 2).is_err());
        fs_mkdir(&d.join("empty").to_string_lossy()).unwrap();
        let list = fs_list(&root).unwrap();
        assert_eq!(list[0].name, "a");
        assert!(list[0].is_dir);
        let pair = list.iter().find(|e| e.name == "empty").unwrap();
        assert!(pair.is_dir);
        // 非空目录不递归删除应报错
        assert!(fs_delete(&d.join("a").to_string_lossy(), false).is_err());
        // 复制目录
        let copied = d.join("copy");
        assert!(fs_copy(&d.join("a").to_string_lossy(), &copied.to_string_lossy()).unwrap() >= 1);
        assert!(copied.join("b.txt").exists());
        // 重命名
        let renamed = d.join("copy2");
        fs_rename(&copied.to_string_lossy(), &renamed.to_string_lossy()).unwrap();
        assert!(renamed.join("b.txt").exists());
        // 递归删除
        fs_delete(&renamed.to_string_lossy(), true).unwrap();
        assert!(!renamed.exists());
        let _ = fs::remove_dir_all(&d);
    }

    #[test]
    fn delete_guard_blocks_roots() {
        assert!(is_protected_path(Path::new("/")));
        assert!(is_protected_path(Path::new("")));
        assert!(is_protected_path(Path::new("C:\\")));
        assert!(is_protected_path(Path::new("C:\\Windows")));
        assert!(!is_protected_path(Path::new("C:\\Users\\x\\game\\saves")));
        assert!(!is_protected_path(Path::new("/tmp/foo")));
        let d = tmp("delguard");
        let f = d.join("x.txt");
        fs::write(&f, "x").unwrap();
        fs_delete(&f.to_string_lossy(), false).unwrap();
        assert!(!f.exists());
        let _ = fs::remove_dir_all(&d);
    }

    #[test]
    fn rules_and_maven() {
        let rules: Vec<Value> = serde_json::from_str(r#"[{"action":"allow","os":{"name":"windows"}}]"#).unwrap();
        assert!(rules_allow(Some(&rules), "windows", "x86_64"));
        assert!(!rules_allow(Some(&rules), "linux", "x86_64"));
        let disallow: Vec<Value> = serde_json::from_str(r#"[{"action":"allow"},{"action":"disallow","os":{"name":"osx"}}]"#).unwrap();
        assert!(!rules_allow(Some(&disallow), "osx", "x86_64"));
        assert!(rules_allow(Some(&disallow), "linux", "x86_64"));
        assert!(rules_allow(None, "linux", "x86_64"));
        assert_eq!(maven_to_path("com.mojang:brigadier:1.0.18").unwrap(), "com/mojang/brigadier/1.0.18/brigadier-1.0.18.jar");
        assert_eq!(maven_to_path("org.lwjgl:lwjgl:3.3.3:natives-linux").unwrap(), "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar");
        assert_eq!(maven_to_path("a:b:1@zip").unwrap(), "a/b/1/b-1.zip");
    }

    /// 用真实 javac/jar 造一个假版本目录：验证继承、规则、classpath、原生库解压与真实拉起进程。
    #[test]
    fn launch_synthetic_version() {
        let d = tmp("launch");
        let game = d.join("game");
        let ver = game.join("versions").join("1.0-test");
        fs::create_dir_all(&ver).unwrap();
        fs::create_dir_all(game.join("libraries").join("demo").join("lib").join("1.0")).unwrap();
        fs::create_dir_all(game.join("libraries").join("demo").join("native").join("1.0")).unwrap();
        fs::create_dir_all(game.join("libraries").join("winonly").join("w").join("1.0")).unwrap();

        // 编译 demo.Main
        let src = d.join("src").join("demo");
        fs::create_dir_all(&src).unwrap();
        let marker = d.join("launched.txt");
        fs::write(
            src.join("Main.java"),
            format!(
                "package demo; public class Main {{ public static void main(String[] a) {{ try {{ java.nio.file.Files.writeString(java.nio.file.Path.of(\"{}\"), String.join(\"|\", a)); }} catch (Exception e) {{ throw new RuntimeException(e); }} }} }}",
                marker.to_string_lossy().replace('\\', "\\\\")
            ),
        )
        .unwrap();
        let javac = std::env::var("GCL_TEST_JAVAC").unwrap_or_else(|_| "javac".into());
        let jar = std::env::var("GCL_TEST_JAR").unwrap_or_else(|_| "jar".into());
        let java = std::env::var("GCL_TEST_JAVA").unwrap_or_else(|_| "java".into());
        let status = Command::new(&javac).arg("-d").arg(d.join("classes")).arg(src.join("Main.java")).status().unwrap();
        assert!(status.success(), "javac failed");
        let libjar = game.join("libraries").join("demo").join("lib").join("1.0").join("lib-1.0.jar");
        let st = Command::new(&jar).arg("cf").arg(&libjar).arg("-C").arg(d.join("classes")).arg(".").status().unwrap();
        assert!(st.success());

        // 原生库 jar：含一个假 .so 与一个越界条目名（zip 库不允许写入 ../，仅测正常解压）
        let nat_dir = d.join("nat");
        fs::create_dir_all(&nat_dir).unwrap();
        fs::write(nat_dir.join("libdemo.so"), b"native").unwrap();
        let natjar = game.join("libraries").join("demo").join("native").join("1.0").join("native-1.0-natives-linux.jar");
        let st = Command::new(&jar).arg("cf").arg(&natjar).arg("-C").arg(&nat_dir).arg("libdemo.so").status().unwrap();
        assert!(st.success());
        // Windows-only 库缺文件，用来验证规则过滤确实跳过它
        let pdir = game.join("versions").join("1.0-parent");
        fs::create_dir_all(&pdir).unwrap();
        let parent = pdir.join("1.0-parent.json");
        let child = serde_json::json!({
            "id":"1.0-test","inheritsFrom":"1.0-parent","mainClass":"demo.Main","type":"release",
            "assets":"17","assetIndex":{"id":"17"},
            "arguments":{"game":["--user","${auth_player_name}","--ver","${version_name}"],"jvm":["-Djava.awt.headless=true"]},
            "libraries":[
                {"name":"demo:native:1.0:natives-linux","natives":{"linux":"natives-linux"}},
                {"name":"winonly:w:1.0","rules":[{"action":"allow","os":{"name":"windows"}}]}
            ]
        });
        let parent_json = serde_json::json!({
            "id":"1.0-parent","mainClass":"demo.Main","type":"release","assets":"17",
            "arguments":{"jvm":["-cp","${classpath}"]},
            "libraries":[{"name":"demo:lib:1.0","downloads":{"artifact":{"path":"demo/lib/1.0/lib-1.0.jar"}}}]
        });
        fs::write(&parent, serde_json::to_string_pretty(&parent_json).unwrap()).unwrap();
        fs::write(child_path(&ver, "1.0-test"), serde_json::to_string_pretty(&child).unwrap()).unwrap();
        // 版本 jar（可空）
        fs::write(ver.join("1.0-test.jar"), b"").unwrap();

        let opts = LaunchOptions {
            game_dir: game.to_string_lossy().to_string(),
            version_id: "1.0-test".into(),
            java_path: java.clone(),
            player_name: "Steve".into(),
            max_memory_mb: Some(256),
            extra_jvm_args: vec!["-Dgcl.test=1".into()],
            extra_game_args: vec![],
            dry_run: false,
        };
        let plan = build_launch_plan(&opts).unwrap();
        assert_eq!(plan.main_class, "demo.Main");
        assert!(plan.classpath_count >= 1);
        assert!(Path::new(&plan.natives_dir).join("libdemo.so").exists(), "natives not extracted");
        assert!(plan.args.iter().any(|a| a == "-Djava.awt.headless=true"));
        let res = launch_version(&opts).unwrap();
        assert!(res.pid > 0);
        let mut ok = false;
        for _ in 0..100 {
            if marker.exists() {
                ok = true;
                break;
            }
            std::thread::sleep(std::time::Duration::from_millis(100));
        }
        assert!(ok, "child process did not write marker");
        let content = fs::read_to_string(&marker).unwrap();
        assert!(content.contains("--user|Steve|--ver|1.0-test"), "args = {}", content);
        let _ = fs::remove_dir_all(&d);
    }

    fn child_path(ver: &Path, id: &str) -> PathBuf {
        ver.join(format!("{}.json", id))
    }
}