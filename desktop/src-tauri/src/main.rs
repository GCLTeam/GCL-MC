#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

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

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![config_export, config_import, read_config])
        .run(tauri::generate_context!())
        .expect("error while running GCL Desktop");
}
