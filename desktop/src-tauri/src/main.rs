#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod engine;

use serde::{Deserialize, Serialize};
use std::fs;

#[derive(Serialize, Deserialize, Default)]
struct GclConfig {
    version: String,
    account_name: Option<String>,
    java_path: Option<String>,
    game_dir: Option<String>,
    renderer: Option<String>,
    theme: Option<String>,
    language: Option<String>,
}

#[tauri::command]
fn config_export(cfg: GclConfig) -> String {
    serde_json::to_string_pretty(&cfg).unwrap_or_else(|_| "{}".into())
}

#[tauri::command]
fn config_import(raw: String) -> Result<GclConfig, String> {
    serde_json::from_str::<GclConfig>(&raw).map_err(|e| e.to_string())
}

#[tauri::command]
fn read_config(path: String) -> Result<String, String> {
    fs::read_to_string(path).map_err(|e| e.to_string())
}

// ── 文件级工具 ──
#[tauri::command]
fn fs_list(path: String) -> Result<Vec<engine::FsEntry>, String> {
    engine::fs_list(&path)
}

#[tauri::command]
fn fs_read_text(path: String, max_bytes: Option<usize>) -> Result<String, String> {
    engine::fs_read_text(&path, max_bytes.unwrap_or(512 * 1024))
}

#[tauri::command]
fn fs_write_text(path: String, content: String) -> Result<u64, String> {
    engine::fs_write_text(&path, &content)
}

#[tauri::command]
fn fs_mkdir(path: String) -> Result<(), String> {
    engine::fs_mkdir(&path)
}

#[tauri::command]
fn fs_rename(from: String, to: String) -> Result<(), String> {
    engine::fs_rename(&from, &to)
}

#[tauri::command]
fn fs_copy(from: String, to: String) -> Result<u32, String> {
    engine::fs_copy(&from, &to)
}

#[tauri::command]
fn fs_delete(path: String, recursive: Option<bool>) -> Result<(), String> {
    engine::fs_delete(&path, recursive.unwrap_or(false))
}

// ── 启动引擎 ──
#[tauri::command]
fn detect_java(extra: Option<String>) -> Vec<engine::JavaInfo> {
    engine::detect_javas(extra.as_deref())
}

#[tauri::command]
fn list_versions(game_dir: String) -> Vec<String> {
    engine::list_versions(&game_dir)
}

#[tauri::command]
fn launch_game(opts: engine::LaunchOptions) -> Result<engine::LaunchResult, String> {
    engine::launch_version(&opts)
}

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![
            config_export,
            config_import,
            read_config,
            fs_list,
            fs_read_text,
            fs_write_text,
            fs_mkdir,
            fs_rename,
            fs_copy,
            fs_delete,
            detect_java,
            list_versions,
            launch_game
        ])
        .run(tauri::generate_context!())
        .expect("error while running GCL Desktop");
}
