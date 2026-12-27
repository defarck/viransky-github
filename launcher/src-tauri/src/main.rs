#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod auth;
mod catalog;
mod official;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::{collections::HashSet,fs,io::Write,path::{Path,PathBuf},process::Command,time::Duration};
use tauri::{AppHandle,Manager};

pub type Result<T> = std::result::Result<T,String>;
pub fn error(e:impl std::fmt::Display)->String{e.to_string()}
pub fn http()->Result<reqwest::Client>{
    reqwest::Client::builder().user_agent("ViranskyLauncher/0.3.0 (github.com/defarck/viransky-github)")
        .redirect(reqwest::redirect::Policy::none()).connect_timeout(Duration::from_secs(10))
        .timeout(Duration::from_secs(40)).build().map_err(error)
}
pub async fn json_response(mut r:reqwest::Response)->Result<Value>{
    let status=r.status();
    if !status.is_success(){return Err(format!("Сервис вернул HTTP {}.",status.as_u16()))}
    let mut bytes=Vec::new();
    while let Some(chunk)=r.chunk().await.map_err(error)?{
        if bytes.len()+chunk.len()>12*1024*1024{return Err("Ответ сервиса слишком велик.".into())}
        bytes.extend_from_slice(&chunk);
    }
    serde_json::from_slice(&bytes).map_err(|_|"Некорректный ответ сервиса.".into())
}
pub fn valid_nick(n:&str)->bool{(3..=16).contains(&n.len())&&n.bytes().all(|b|b.is_ascii_alphanumeric()||b==b'_')}
pub fn safe_id(n:&str)->bool{(1..=64).contains(&n.len())&&n.bytes().all(|b|b.is_ascii_alphanumeric()||b==b'-'||b==b'_')
    && !reserved_name(n)}
pub fn reserved_name(name:&str)->bool{
    let base=name.split('.').next().unwrap_or("").to_ascii_uppercase();
    base.is_empty()||matches!(base.as_str(),"CON"|"PRN"|"AUX"|"NUL")
        ||((base.starts_with("COM")||base.starts_with("LPT"))&&base.len()==4&&base.as_bytes()[3].is_ascii_digit())
}
pub fn valid_version(n:&str)->bool{(1..=40).contains(&n.len())&&n.bytes().all(|b|b.is_ascii_alphanumeric()||b"._-".contains(&b))}
pub fn valid_loader(s:&str)->bool{matches!(s,"vanilla"|"fabric"|"forge"|"neoforge"|"quilt")}
#[derive(Clone,Debug,Serialize,Deserialize)]
#[serde(rename_all="camelCase")]
pub struct Profile{pub id:String,pub name:String,pub version:String,pub loader:String,pub memory_gb:u8}
#[derive(Clone,Debug,Serialize,Deserialize)]
pub struct Server{pub name:String,pub address:String}
#[derive(Clone,Debug,Serialize,Deserialize)]
#[serde(rename_all="camelCase")]
pub struct Data{
    pub guests:Vec<String>,pub active_guest:String,pub profiles:Vec<Profile>,pub selected_profile:String,
    pub servers:Vec<Server>,pub launcher_exe:String,pub client_id:String
}
fn default_data()->Data{
    Data{guests:vec![],active_guest:String::new(),profiles:vec![Profile{id:"default".into(),name:"Minecraft".into(),version:"1.21.1".into(),loader:"fabric".into(),memory_gb:4}],
        selected_profile:"default".into(),servers:vec![],launcher_exe:String::new(),client_id:String::new()}
}
fn valid_label(s:&str)->bool{!s.trim().is_empty()&&s.chars().count()<=64&&!s.chars().any(char::is_control)}
fn validate(d:&Data)->Result<()>{
    if d.guests.len()>64||d.profiles.is_empty()||d.profiles.len()>128||d.servers.len()>128{return Err("Превышен лимит профилей.".into())}
    let mut guests=HashSet::new();
    if d.guests.iter().any(|g|!valid_nick(g)||!guests.insert(g.to_ascii_lowercase()))||
       (!d.active_guest.is_empty()&&!d.guests.contains(&d.active_guest)){return Err("Некорректный гостевой профиль.".into())}
    let mut ids=HashSet::new();
    for p in &d.profiles {
        if !safe_id(&p.id)||!ids.insert(p.id.to_ascii_lowercase())||!valid_label(&p.name)||!valid_version(&p.version)||!valid_loader(&p.loader)||!(2..=32).contains(&p.memory_gb){return Err("Некорректная игровая сборка.".into())}
    }
    if !d.profiles.iter().any(|p|p.id==d.selected_profile){return Err("Сборка не выбрана.".into())}
    for s in &d.servers{
        if !valid_label(&s.name)||s.address.is_empty()||s.address.len()>255||!s.address.bytes().all(|b|b.is_ascii_alphanumeric()||b".-:[]".contains(&b)){return Err("Некорректный адрес сервера.".into())}
    }
    if !d.client_id.is_empty()&&!auth::valid_client(&d.client_id){return Err("Client ID должен быть UUID.".into())}
    if !d.launcher_exe.is_empty()&&!Path::new(&d.launcher_exe).is_absolute(){return Err("Нужен абсолютный путь к официальному лаунчеру.".into())}
    Ok(())
}
fn root(app:&AppHandle)->Result<PathBuf>{app.path().app_data_dir().map_err(error)}
#[tauri::command]
fn load_data(app:AppHandle)->Result<Data>{
    let folder=root(&app)?;
    match fs::read(folder.join("launcher-v3.json")){
        Ok(b)=>{let data=serde_json::from_slice(&b).map_err(error)?;validate(&data)?;Ok(data)},
        Err(e) if e.kind()==std::io::ErrorKind::NotFound=>{
            let mut d=default_data();
            if let Ok(bytes)=fs::read(folder.join("settings.json")){
                if let Ok(v)=serde_json::from_slice::<Value>(&bytes){
                    if let Some(n)=v["guestNick"].as_str().filter(|n|valid_nick(n)){d.guests.push(n.into());d.active_guest=n.into()}
                    if let Some(m)=v["memoryGb"].as_u64().filter(|m|(2..=32).contains(m)){d.profiles[0].memory_gb=m as u8}
                }
            }
            Ok(d)
        },
        Err(e)=>Err(error(e))
    }
}
#[tauri::command]
fn save_data(app:AppHandle,data:Data)->Result<Data>{
    validate(&data)?;
    let folder=root(&app)?;fs::create_dir_all(&folder).map_err(error)?;
    let mut f=tempfile::NamedTempFile::new_in(&folder).map_err(error)?;
    f.write_all(&serde_json::to_vec_pretty(&data).map_err(error)?).map_err(error)?;
    f.persist(folder.join("launcher-v3.json")).map_err(error)?;
    Ok(data)
}
pub fn profile(app:&AppHandle,id:&str)->Result<Profile>{
    load_data(app.clone())?.profiles.into_iter().find(|p|p.id==id).ok_or("Сборка не найдена.".into())
}
pub fn profile_dir(app:&AppHandle,id:&str)->Result<PathBuf>{
    if !safe_id(id){return Err("Некорректная сборка.".into())}
    let _=profile(app,id)?;
    let root=root(app)?;fs::create_dir_all(&root).map_err(error)?;
    let root=fs::canonicalize(root).map_err(error)?;
    let instances=root.join("instances");
    fs::create_dir_all(&instances).map_err(error)?;
    if fs::canonicalize(&instances).map_err(error)?!=instances{return Err("Папка instances не должна быть ссылкой.".into())}
    let dir=instances.join(id);
    fs::create_dir_all(&dir).map_err(error)?;
    if fs::canonicalize(&dir).map_err(error)?!=dir{return Err("Папка сборки не должна быть ссылкой.".into())}
    Ok(dir)
}
#[tauri::command]
fn instance_path(app:AppHandle,profile_id:String)->Result<String>{
    Ok(profile_dir(&app,&profile_id)?.to_string_lossy().into_owned())
}
#[tauri::command]
fn open_instance(app:AppHandle,profile_id:String)->Result<()>{
    let dir=profile_dir(&app,&profile_id)?;
    #[cfg(target_os="windows")]
    Command::new("explorer.exe").arg(dir).spawn().map_err(error)?;
    #[cfg(not(target_os="windows"))]
    Command::new("xdg-open").arg(dir).spawn().map_err(error)?;
    Ok(())
}
#[tauri::command]
async fn game_versions()->Result<Vec<String>>{
    let v=json_response(http()?.get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json").send().await.map_err(error)?).await?;
    let versions=v["versions"].as_array().ok_or("Нет списка версий.")?;
    Ok(versions.iter().filter(|v|v["type"]=="release").filter_map(|v|v["id"].as_str()).filter(|v|valid_version(v)).take(150).map(str::to_owned).collect())
}
#[tauri::command]
fn open_game(app:AppHandle)->Result<()>{
    let data=load_data(app)?;
    official::start_official(&data.launcher_exe)
}
#[tauri::command]
fn open_external(url:String)->Result<()>{
    let u=url::Url::parse(&url).map_err(error)?;
    let allowed=matches!(u.host_str(),Some("modrinth.com"|"www.curseforge.com"|"curseforge.com"|"microsoft.com"|"www.microsoft.com"|"login.microsoftonline.com"));
    if u.scheme()!="https"||!allowed||!u.username().is_empty()||u.password().is_some()||u.port().is_some(){return Err("Внешний адрес запрещён.".into())}
    #[cfg(target_os="windows")]
    Command::new("explorer.exe").arg(u.as_str()).spawn().map_err(error)?;
    #[cfg(not(target_os="windows"))]
    Command::new("xdg-open").arg(u.as_str()).spawn().map_err(error)?;
    Ok(())
}
fn main(){
    tauri::Builder::default().manage(auth::AuthState::default()).manage(catalog::DownloadLock::default())
      .invoke_handler(tauri::generate_handler![load_data,save_data,instance_path,open_instance,game_versions,open_game,open_external,
        auth::begin_microsoft,auth::poll_microsoft,auth::cancel_microsoft,
        catalog::search_mods,catalog::install_modrinth])
      .run(tauri::generate_context!()).expect("Viransky Launcher failed");
}
#[cfg(test)]
mod tests{
    use super::*;
    #[test]fn data_validation(){
        let mut d=default_data();assert!(validate(&d).is_ok());
        d.profiles[0].id="../bad".into();assert!(validate(&d).is_err());
        d=default_data();d.guests=vec!["Guest".into(),"guest".into()];assert!(validate(&d).is_err());
        d=default_data();d.servers.push(Server{name:"Example".into(),address:"example.org:25565".into()});assert!(validate(&d).is_ok());
    }
    #[test]fn safe_names(){for s in ["..","../x","CON","LPT1","AUX"]{assert!(!safe_id(s))}assert!(safe_id("test-123"))}
}
