#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use sha2::{Digest, Sha256};
use std::{collections::HashSet, fs, io::{Read, Write}, path::{Path, PathBuf}, process::Command, time::Duration};
use tauri::{AppHandle, Manager, State};
use url::Url;

type Result<T> = std::result::Result<T, String>;
const GAME: &str = "26.2";
const MAX_BYTES: u64 = 256 * 1024 * 1024;

#[derive(Clone, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
struct Settings {
    #[serde(default = "default_distribution")]
    distribution_url: String,
    #[serde(default)]
    guest_nick: String,
    game_dir: String,
    launcher_exe: String,
    memory_gb: u8,
}
fn default_distribution() -> String {
    "https://raw.githubusercontent.com/defarck/viransky-github/main/launcher/distribution/".into()
}
fn valid_nick(nick: &str) -> bool {
    (3..=16).contains(&nick.len()) && nick.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_')
}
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
fn distribution_url(value: &str) -> Result<Url> {
    let mut url = Url::parse(value).map_err(|_| "Некорректный URL обновлений.")?;
    if url.scheme() != "https" || url.host_str().is_none() || !url.username().is_empty()
        || url.password().is_some() || url.query().is_some() || url.fragment().is_some() {
        return Err("Адрес обновлений должен использовать HTTPS.".into());
    }
    if !url.path().ends_with('/') {
        let path = format!("{}/", url.path());
        url.set_path(&path);
    }
    Ok(url)
}
fn validate_settings(s: &Settings) -> Result<()> {
    distribution_url(&s.distribution_url)?;
    if !s.guest_nick.is_empty() && !valid_nick(&s.guest_nick) { return Err("Ник: 3–16 латинских символов, цифры или _.".into()); }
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
            distribution_url: default_distribution(),
            guest_nick: String::new(),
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
fn reserved_name(name: &str) -> bool {
    let base = name.split('.').next().unwrap_or("").to_ascii_uppercase();
    base.is_empty() || matches!(base.as_str(), "CON" | "PRN" | "AUX" | "NUL")
        || ((base.starts_with("COM") || base.starts_with("LPT")) && base.len() == 4
            && matches!(base.as_bytes()[3], b'0'..=b'9'))
}
fn validate_manifest(m: &Manifest) -> Result<()> {
    let mut names = HashSet::new();
    if m.version.is_empty() || m.game_version != GAME || m.files.is_empty() || m.files.len() > 128 {
        return Err("Сборка не опубликована или несовместима.".into());
    }
    for f in &m.files {
        if f.name.len() > 100 || !f.name.ends_with(".jar") || reserved_name(&f.name) ||
            !f.name.bytes().all(|b| b.is_ascii_alphanumeric() || b"._-".contains(&b)) ||
            !names.insert(f.name.to_ascii_lowercase()) || f.size == 0 || f.size > MAX_BYTES ||
            f.sha256.len() != 64 || !f.sha256.bytes().all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b)) {
            return Err("Некорректный файл в манифесте.".into());
        }
    }
    Ok(())
}
async fn manifest(client: &Client, base: &Url) -> Result<Manifest> {
    let response = client.get(base.join("manifest.json").map_err(error)?).send().await
        .map_err(|_| "Хранилище обновлений недоступно.".to_string())?;
    if response.status() == reqwest::StatusCode::NOT_FOUND {
        return Err("Сборка CSC ещё не опубликована разработчиком.".into());
    }
    let value = response_json(response).await?;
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
    let base = distribution_url(&s.distribution_url)?;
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
// Launch the installed official client. No third-party executable is downloaded
// and no Minecraft account or authentication token is manufactured.
fn start_official(settings: &Settings) -> Result<()> {
    if !settings.launcher_exe.is_empty() {
        let path = Path::new(&settings.launcher_exe);
        if !path.is_file() || !path.is_absolute() || path.extension().and_then(|x| x.to_str())
            .map(|s| s.eq_ignore_ascii_case("exe")) != Some(true) {
            return Err("Указанный Minecraft Launcher не найден. Очисти путь для автопоиска.".into());
        }
        Command::new(path).spawn().map_err(error)?;
        return Ok(());
    }
    #[cfg(target_os = "windows")]
    {
        for env in ["ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA"] {
            if let Some(root) = std::env::var_os(env) {
                let path = PathBuf::from(root).join("Minecraft Launcher").join("MinecraftLauncher.exe");
                if path.is_file() {
                    Command::new(path).spawn().map_err(error)?;
                    return Ok(());
                }
            }
        }
        // Microsoft's Store edition has a Start-menu app ID instead of a normal EXE.
        use std::os::windows::process::CommandExt;
        let status = Command::new("powershell.exe")
            .creation_flags(0x08000000)
            .args(["-NoProfile", "-NonInteractive", "-Command",
                r"$a = Get-StartApps | Where-Object { $_.Name -eq 'Minecraft Launcher' } | Select-Object -First 1; if (-not $a) { exit 1 }; Start-Process explorer.exe -ArgumentList ('shell:AppsFolder\' + $a.AppID); if (-not $?) { exit 1 }"])
            .status().map_err(error)?;
        if status.success() { return Ok(()); }
    }
    Err("Установленный Minecraft Launcher не найден. Установи его или укажи путь в настройках.".into())
}
#[tauri::command]
async fn open_minecraft(app: AppHandle, state: State<'_,InstallLock>, update: bool) -> Result<()> {
    let settings = get_settings(app.clone())?;
    if !valid_nick(&settings.guest_nick) { return Err("Сначала укажи гостевой ник.".into()); }
    if update {
        let report = inspect_install(app.clone(),state,true).await?;
        if report.verified != report.total { return Err("Не все файлы CSC проверены.".into()); }
    }
    start_official(&settings)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn guest_validation() {
        assert!(valid_nick("Arena_123"));
        for bad in ["ab", "spaces here", "кириллица", "too_long_for_guest_name"] { assert!(!valid_nick(bad)); }
    }
    #[test] fn static_https_distribution() {
        let u = distribution_url("https://example.org/csc").unwrap();
        assert_eq!(u.join("manifest.json").unwrap().as_str(), "https://example.org/csc/manifest.json");
        for bad in ["http://localhost:8765", "file:///tmp/mods/", "https://user@example.org/", "https://example.org/?x=1"] {
            assert!(distribution_url(bad).is_err());
        }
    }
    #[test] fn migrates_old_settings() {
        let old = r#"{"serviceUrl":"http://127.0.0.1:8765","gameDir":"C:/game","launcherExe":"","memoryGb":4}"#;
        let s: Settings = serde_json::from_str(old).unwrap();
        assert_eq!(s.distribution_url, default_distribution());
        assert!(s.guest_nick.is_empty());
    }
    #[test] fn file_hash_verification() {
        let dir = tempfile::tempdir().unwrap();
        let path = dir.path().join("arena-core.jar");
        let bytes = b"sample";
        let f = ModFile { name:"arena-core.jar".into(),sha256:format!("{:x}",Sha256::digest(bytes)),size:bytes.len() as u64 };
        assert!(!check(&path,&f).unwrap());
        fs::write(&path,bytes).unwrap();
        assert!(check(&path,&f).unwrap());
        fs::write(&path,b"tamper").unwrap();
        assert!(!check(&path,&f).unwrap());
    }
    #[test] fn manifest_rejects_invalid_names() {
        for name in ["../bad.jar", "NUL.jar", "COM1.jar", "a/b.jar"] {
            let m = Manifest { version:"1".into(),game_version:GAME.into(),files:vec![ModFile {name:name.into(),sha256:"0".repeat(64),size:1}] };
            assert!(validate_manifest(&m).is_err());
        }
    }
}

fn main() {
    tauri::Builder::default()
        .manage(InstallLock(tokio::sync::Mutex::new(())))
        .invoke_handler(tauri::generate_handler![get_settings,save_settings,inspect_install,open_minecraft])
        .run(tauri::generate_context!()).expect("Viransky Launcher failed");
}
