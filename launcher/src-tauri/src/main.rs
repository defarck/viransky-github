#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use reqwest::{Client, Method};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use sha2::{Digest, Sha256};
use std::{collections::HashSet, fs, io::{Read, Write}, path::{Path, PathBuf}, process::Command, time::Duration};
use tauri::{AppHandle, Manager, State};
use url::Url;

type Result<T> = std::result::Result<T, String>;
const GAME: &str = "26.2";
const MAX_BYTES: u64 = 256 * 1024 * 1024;

#[derive(Clone, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
struct Settings { service_url: String, game_dir: String, launcher_exe: String, memory_gb: u8 }
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Manifest { version: String, game_version: String, files: Vec<ModFile> }
#[derive(Deserialize)]
struct ModFile { name: String, sha256: String, size: u64 }
#[derive(Serialize)]
struct InstallReport { version: String, total: usize, verified: usize }
struct InstallLock(tokio::sync::Mutex<()>);

fn error(e: impl std::fmt::Display) -> String { e.to_string() }
fn settings_path(app: &AppHandle) -> Result<PathBuf> {
    Ok(app.path().app_data_dir().map_err(error)?.join("settings.json"))
}
fn service_url(value: &str) -> Result<Url> {
    let mut url = Url::parse(value).map_err(|_| "Некорректный URL сервиса.")?;
    let local = matches!(url.host_str(), Some("127.0.0.1" | "localhost" | "[::1]"));
    if !(url.scheme() == "https" || (local && url.scheme() == "http"))
        || url.host_str().is_none() || !url.username().is_empty() || url.password().is_some()
        || url.query().is_some() || url.fragment().is_some() || url.path() != "/" {
        return Err("Сервис должен использовать HTTPS; HTTP разрешён только для локальной разработки.".into());
    }
    url.set_path("/");
    Ok(url)
}
fn validate_settings(s: &Settings) -> Result<()> {
    service_url(&s.service_url)?;
    if !(2..=16).contains(&s.memory_gb) { return Err("Выбери 2–16 ГБ.".into()); }
    if !Path::new(&s.game_dir).is_absolute() { return Err("Укажи абсолютный путь к папке сборки.".into()); }
    if !s.launcher_exe.is_empty() && !Path::new(&s.launcher_exe).is_absolute() {
        return Err("Укажи абсолютный путь к установленному Minecraft Launcher.".into());
    }
    Ok(())
}
#[tauri::command]
fn get_settings(app: AppHandle) -> Result<Settings> {
    let path = settings_path(&app)?;
    match fs::read(&path) {
        Ok(bytes) => serde_json::from_slice(&bytes).map_err(error),
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => Ok(Settings {
            service_url: "http://127.0.0.1:8765".into(),
            game_dir: path.parent().ok_or("Нет папки данных.")?.join("game").to_string_lossy().into_owned(),
            launcher_exe: String::new(), memory_gb: 4
        }),
        Err(e) => Err(error(e))
    }
}
#[tauri::command]
fn save_settings(app: AppHandle, settings: Settings) -> Result<Settings> {
    validate_settings(&settings)?;
    let path = settings_path(&app)?;
    let parent = path.parent().ok_or("Нет папки данных.")?;
    fs::create_dir_all(parent).map_err(error)?;
    let mut temp = tempfile::NamedTempFile::new_in(parent).map_err(error)?;
    temp.write_all(&serde_json::to_vec_pretty(&settings).map_err(error)?).map_err(error)?;
    temp.persist(&path).map_err(error)?;
    Ok(settings)
}
fn client() -> Result<Client> {
    Client::builder().redirect(reqwest::redirect::Policy::none())
        .connect_timeout(Duration::from_secs(8)).timeout(Duration::from_secs(300)).build().map_err(error)
}
async fn response_json(mut response: reqwest::Response) -> Result<Value> {
    let status = response.status();
    if response.content_length().unwrap_or(0) > 2 * 1024 * 1024 { return Err("Слишком большой ответ сервиса.".into()); }
    let mut bytes = Vec::new();
    while let Some(chunk) = response.chunk().await.map_err(error)? {
        if bytes.len() + chunk.len() > 2 * 1024 * 1024 { return Err("Слишком большой ответ сервиса.".into()); }
        bytes.extend_from_slice(&chunk);
    }
    let value: Value = serde_json::from_slice(&bytes).map_err(|_| "Некорректный ответ сервиса.")?;
    if !status.is_success() { return Err(value["error"].as_str().unwrap_or("Сервис вернул ошибку.").to_string()); }
    Ok(value)
}
#[tauri::command]
async fn account_request(app: AppHandle, action: String, username: Option<String>, password: Option<String>, token: Option<String>) -> Result<Value> {
    let endpoint = match action.as_str() {
        "register" => "api/register", "login" => "api/login", "logout" => "api/logout", "me" => "api/me",
        _ => return Err("Неизвестная операция.".into())
    };
    let s = get_settings(app)?;
    let mut req = client()?.request(if action == "me" {Method::GET} else {Method::POST}, service_url(&s.service_url)?.join(endpoint).map_err(error)?);
    if action == "login" || action == "register" {
        req = req.json(&json!({"username":username,"password":password}));
    }
    if let Some(token) = token { req = req.bearer_auth(token); }
    response_json(req.send().await.map_err(|_| "Сервис аккаунтов недоступен. Проверь адрес в настройках.".to_string())?).await
}
fn validate_manifest(m: &Manifest) -> Result<()> {
    let mut names = HashSet::new();
    if m.version.is_empty() || m.game_version != GAME || m.files.is_empty() || m.files.len() > 128 {
        return Err("Сборка не опубликована или несовместима.".into());
    }
    for f in &m.files {
        if f.name.len() > 100 || !f.name.ends_with(".jar") ||
            !f.name.bytes().all(|b| b.is_ascii_alphanumeric() || b"._-".contains(&b)) ||
            !names.insert(f.name.to_ascii_lowercase()) || f.size == 0 || f.size > MAX_BYTES ||
            f.sha256.len() != 64 || !f.sha256.bytes().all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b)) {
            return Err("Некорректный файл в манифесте.".into());
        }
    }
    Ok(())
}
async fn manifest(client: &Client, base: &Url) -> Result<Manifest> {
    let value = response_json(client.get(base.join("api/manifest").map_err(error)?).send().await.map_err(|_| "Сервис обновлений недоступен.".to_string())?).await?;
    let m: Manifest = serde_json::from_value(value).map_err(error)?;
    validate_manifest(&m)?;
    Ok(m)
}
fn mods_dir(settings: &Settings) -> Result<PathBuf> {
    let game = Path::new(&settings.game_dir);
    fs::create_dir_all(game).map_err(error)?;
    let root = fs::canonicalize(game).map_err(error)?;
    let mods = root.join("mods");
    fs::create_dir_all(&mods).map_err(error)?;
    if fs::canonicalize(&mods).map_err(error)? != mods { return Err("Папка mods не должна быть ссылкой.".into()); }
    Ok(mods)
}
fn check(path: &Path, spec: &ModFile) -> Result<bool> {
    let meta = match fs::symlink_metadata(path) {
        Ok(meta) => meta,
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => return Ok(false),
        Err(e) => return Err(error(e))
    };
    if !meta.is_file() || meta.file_type().is_symlink() { return Err("Недопустимый файл в папке mods.".into()); }
    if meta.len() != spec.size { return Ok(false); }
    let mut file = fs::File::open(path).map_err(error)?;
    let mut hash = Sha256::new();
    let mut buf = [0u8; 65536];
    loop {
        let n = file.read(&mut buf).map_err(error)?;
        if n == 0 { break; }
        hash.update(&buf[..n]);
    }
    Ok(format!("{:x}", hash.finalize()) == spec.sha256)
}
async fn download(client: &Client, base: &Url, dir: &Path, spec: &ModFile) -> Result<()> {
    let mut response = client.get(base.join(&format!("assets/{}",spec.name)).map_err(error)?)
        .send().await.map_err(error)?.error_for_status().map_err(error)?;
    if response.content_length().is_some_and(|n| n != spec.size) { return Err("Неверный размер загрузки.".into()); }
    let mut temp = tempfile::NamedTempFile::new_in(dir).map_err(error)?;
    let mut hash = Sha256::new();
    let mut size = 0u64;
    while let Some(chunk) = response.chunk().await.map_err(error)? {
        size += chunk.len() as u64;
        if size > spec.size { return Err("Размер загрузки превышен.".into()); }
        hash.update(&chunk);
        temp.write_all(&chunk).map_err(error)?;
    }
    if size != spec.size || format!("{:x}",hash.finalize()) != spec.sha256 {
        return Err(format!("Контрольная сумма {} не совпала; файл не установлен.",spec.name));
    }
    temp.as_file().sync_all().map_err(error)?;
    let target = dir.join(&spec.name);
    let _ = check(&target,spec)?;
    temp.persist(target).map_err(error)?;
    Ok(())
}
#[tauri::command]
async fn inspect_install(app: AppHandle, state: State<'_,InstallLock>, install: bool) -> Result<InstallReport> {
    let _guard = state.inner().0.lock().await;
    let s = get_settings(app)?;
    validate_settings(&s)?;
    let base = service_url(&s.service_url)?;
    let client = client()?;
    let m = manifest(&client,&base).await?;
    let dir = mods_dir(&s)?;
    let mut verified = 0;
    for f in &m.files {
        if check(&dir.join(&f.name),f)? { verified += 1; }
        else if install { download(&client,&base,&dir,f).await?; verified += 1; }
    }
    Ok(InstallReport {version:m.version,total:m.files.len(),verified})
}
#[tauri::command]
async fn open_minecraft(app: AppHandle, state: State<'_,InstallLock>) -> Result<()> {
    let report = inspect_install(app.clone(),state,false).await?;
    if report.verified != report.total { return Err("Сначала установи сборку CSC.".into()); }
    let s = get_settings(app)?;
    let path = Path::new(&s.launcher_exe);
    if !path.is_file() || !path.is_absolute() || path.extension().and_then(|x| x.to_str()).map(|s|s.eq_ignore_ascii_case("exe")) != Some(true) {
        return Err("В настройках укажи путь к установленному Minecraft Launcher (.exe).".into());
    }
    // Never mint Minecraft credentials or launch the game with a fake session.
    Command::new(path).spawn().map_err(error)?;
    Ok(())
}
fn main() {
    tauri::Builder::default()
        .manage(InstallLock(tokio::sync::Mutex::new(())))
        .invoke_handler(tauri::generate_handler![get_settings,save_settings,account_request,inspect_install,open_minecraft])
        .run(tauri::generate_context!()).expect("Viransky Launcher failed");
}
