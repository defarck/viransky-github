use crate::{error,http,json_response,profile,profile_dir,reserved_name,safe_id,Result};
use serde::Serialize;
use serde_json::{json,Value};
use sha2::{Digest,Sha512};
use std::{fs,io::{Read,Write}};
use tauri::{AppHandle,State};
const MODRINTH:&str="https://api.modrinth.com/v2";
const CURSE:&str="https://api.curseforge.com/v1";
const MAX:u64=256*1024*1024;
#[derive(Default)]
pub struct DownloadLock(tokio::sync::Mutex<()>);
#[derive(Serialize)]
pub struct Entry{id:String,title:String,description:String,downloads:u64,url:String}
fn text(v:&Value,k:&str)->String{v[k].as_str().unwrap_or("").to_owned()}
fn facet(version:&str,loader:&str)->String{json!([["project_type:mod"],[format!("versions:{version}")],[format!("categories:{loader}")]]).to_string()}
fn cf_loader(loader:&str)->Option<u8>{match loader{"forge"=>Some(1),"fabric"=>Some(4),"quilt"=>Some(5),"neoforge"=>Some(6),_=>None}}
#[tauri::command]
pub async fn search_mods(app:AppHandle,source:String,query:String,profile_id:String,api_key:Option<String>)->Result<Vec<Entry>>{
    let p=profile(&app,&profile_id)?;
    if p.loader=="vanilla"{return Err("Выбери сборку с Fabric, Forge, NeoForge или Quilt.".into())}
    if query.len()>200{return Err("Слишком длинный запрос.".into())}
    let c=http()?;
    if source=="modrinth"{
        let facets=facet(&p.version,&p.loader);
        let v=json_response(c.get(format!("{MODRINTH}/search")).query(&[("query",query.as_str()),("limit","20"),("facets",facets.as_str())]).send().await.map_err(error)?).await?;
        let hits=v["hits"].as_array().ok_or("Modrinth не вернул список.")?;
        return Ok(hits.iter().filter(|x|safe_id(x["project_id"].as_str().unwrap_or(""))).map(|x|Entry{id:text(x,"project_id"),title:text(x,"title"),description:text(x,"description"),downloads:x["downloads"].as_u64().unwrap_or(0),url:format!("https://modrinth.com/mod/{}",text(x,"project_id"))}).collect())
    }
    if source=="curseforge"{
        let key=api_key.filter(|s|!s.trim().is_empty()&&s.len()<512).ok_or("Для CurseForge нужен официальный API key.")?;
        let loader=cf_loader(&p.loader).ok_or("Неподдерживаемый загрузчик.")?.to_string();
        let v=json_response(c.get(format!("{CURSE}/mods/search")).header("x-api-key",key).query(&[("gameId","432"),("classId","6"),("searchFilter",query.as_str()),("gameVersion",p.version.as_str()),("modLoaderType",loader.as_str()),("pageSize","20")]).send().await.map_err(|_|"Не удалось обратиться к CurseForge.")?).await?;
        return Ok(v["data"].as_array().ok_or("CurseForge не вернул список.")?.iter().filter_map(|x|{
            let id=x["id"].as_u64()?;Some(Entry{id:id.to_string(),title:text(x,"name"),description:text(x,"summary"),downloads:x["downloadCount"].as_u64().unwrap_or(0),url:format!("https://www.curseforge.com/minecraft/mc-mods/{}",text(x,"slug"))})
        }).collect())
    }
    Err("Неизвестный каталог.".into())
}
fn safe_jar(name:&str)->bool{
    name.len()<=160&&name.ends_with(".jar")&&!name.starts_with('.')&&!reserved_name(name)
        && name.bytes().all(|b|b.is_ascii_alphanumeric()||b"._-+".contains(&b))
}
fn cdn_url(s:&str)->Result<url::Url>{
    let u=url::Url::parse(s).map_err(error)?;
    if u.scheme()!="https"||u.host_str()!=Some("cdn.modrinth.com")||!u.username().is_empty()||u.password().is_some()||u.port().is_some(){return Err("Непроверенный адрес файла.".into())}Ok(u)
}
#[derive(Serialize)]
pub struct Install{filename:String,version:String,required_dependencies:usize,already_installed:bool}
#[tauri::command]
pub async fn install_modrinth(app:AppHandle,state:State<'_,DownloadLock>,profile_id:String,project_id:String)->Result<Install>{
    let _guard=state.inner().0.lock().await;
    let p=profile(&app,&profile_id)?;
    if p.loader=="vanilla"||!safe_id(&project_id){return Err("Некорректный мод или профиль.".into())}
    let c=http()?;
    let loaders=json!([p.loader]).to_string();let games=json!([p.version]).to_string();
    let v=json_response(c.get(format!("{MODRINTH}/project/{project_id}/version")).query(&[("loaders",loaders),("game_versions",games)]).send().await.map_err(error)?).await?;
    let versions=v.as_array().ok_or("Неполный ответ Modrinth.")?;
    let ver=versions.iter().find(|x|x["version_type"]=="release").or_else(||versions.first()).ok_or("Совместимых файлов нет.")?;
    let files=ver["files"].as_array().ok_or("Файлы отсутствуют.")?;
    let file=files.iter().find(|x|x["primary"]==true).or_else(||files.first()).ok_or("Файл отсутствует.")?;
    let name=text(file,"filename");let hash=text(&file["hashes"],"sha512");let size=file["size"].as_u64().unwrap_or(0);
    if !safe_jar(&name)||hash.len()!=128||!hash.bytes().all(|b|b.is_ascii_hexdigit())||size==0||size>MAX{return Err("Небезопасные метаданные файла.".into())}
    let url=cdn_url(&text(file,"url"))?;
    let dir=profile_dir(&app,&profile_id)?.join("mods");
    fs::create_dir_all(&dir).map_err(error)?;
    if fs::canonicalize(&dir).map_err(error)?!=dir{return Err("Папка mods не должна быть ссылкой.".into())}
    let target=dir.join(&name);
    let deps=ver["dependencies"].as_array().map(|d|d.iter().filter(|x|x["dependency_type"]=="required").count()).unwrap_or(0);
    let mut result=Install{filename:name,version:text(ver,"version_number"),required_dependencies:deps,already_installed:false};
    match fs::symlink_metadata(&target){
        Ok(m)=>{
            if !m.is_file()||m.file_type().is_symlink()||m.len()!=size{return Err("Файл с таким именем уже существует; не перезаписываем.".into())}
            let mut f=fs::File::open(&target).map_err(error)?;let mut h=Sha512::new();let mut buf=[0u8;65536];
            loop{let n=f.read(&mut buf).map_err(error)?;if n==0{break}h.update(&buf[..n])}
            if !format!("{:x}",h.finalize()).eq_ignore_ascii_case(&hash){return Err("Файл с таким именем уже существует и отличается.".into())}
            result.already_installed=true;return Ok(result)
        },
        Err(e) if e.kind()==std::io::ErrorKind::NotFound=>{},
        Err(e)=>return Err(error(e))
    }
    let mut res=c.get(url).send().await.map_err(error)?.error_for_status().map_err(error)?;
    let mut temp=tempfile::NamedTempFile::new_in(&dir).map_err(error)?;
    let mut digest=Sha512::new();let mut length=0u64;
    while let Some(part)=res.chunk().await.map_err(error)?{
        length+=part.len() as u64;if length>size{return Err("Файл больше заявленного.".into())}
        digest.update(&part);temp.write_all(&part).map_err(error)?;
    }
    if length!=size||!format!("{:x}",digest.finalize()).eq_ignore_ascii_case(&hash){return Err("SHA-512 или размер не совпал.".into())}
    temp.as_file().sync_all().map_err(error)?;
    temp.persist_noclobber(target).map_err(error)?;
    Ok(result)
}
#[cfg(test)]
mod tests{use super::*;#[test]fn safe_downloads(){assert!(safe_jar("sodium-1.2+mc.jar"));for n in ["../x.jar","CON.jar","x.exe",".x.jar"]{assert!(!safe_jar(n))}assert!(cdn_url("https://cdn.modrinth.com/data/test.jar").is_ok());assert!(cdn_url("https://cdn.modrinth.com.evil.test/test.jar").is_err());}
#[test]fn filters(){assert!(facet("1.21.1","fabric").contains("categories:fabric"));assert_eq!(cf_loader("neoforge"),Some(6));}}
