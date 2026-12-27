use crate::{error,http,json_response,Result};
use serde::Serialize;
use serde_json::{json,Value};
use std::time::{Duration,Instant};
use tauri::State;

const AUTH:&str="https://login.microsoftonline.com/consumers/oauth2/v2.0";
#[derive(Default)]
pub struct AuthState(tokio::sync::Mutex<Option<Pending>>);
struct Pending{client:String,code:String,expires:Instant,next:Instant,interval:Duration}
#[derive(Serialize)]
#[serde(rename_all="camelCase")]
pub struct Device{user_code:String,verification_uri:String,interval:u64,expires_in:u64}
#[derive(Serialize)]
pub struct Account{id:String,name:String}
#[derive(Serialize)]
pub struct Poll{status:String,account:Option<Account>,interval:u64}
pub fn valid_client(s:&str)->bool{
    s.len()==36&&s.bytes().enumerate().all(|(i,b)|if [8,13,18,23].contains(&i){b==b'-'}else{b.is_ascii_hexdigit()})
}
fn field(v:&Value,k:&str)->Result<String>{v[k].as_str().filter(|s|!s.is_empty()).map(str::to_owned).ok_or_else(||"Неполный ответ Microsoft.".into())}
#[tauri::command]
pub async fn begin_microsoft(state:State<'_,AuthState>,client_id:String)->Result<Device>{
    if !valid_client(&client_id){return Err("Укажи собственный зарегистрированный Microsoft Client ID.".into())}
    let mut lock=state.inner().0.lock().await;
    *lock=None;
    let request=http()?.post(format!("{AUTH}/devicecode")).form(&[("client_id",client_id.as_str()),("scope","XboxLive.signin")]);
    let v=json_response(request.send().await.map_err(error)?).await?;
    let interval=v["interval"].as_u64().unwrap_or(5).clamp(5,60);
    let expires=v["expires_in"].as_u64().unwrap_or(900).min(1800);
    let verification_uri=field(&v,"verification_uri")?;
    let u=url::Url::parse(&verification_uri).map_err(error)?;
    if u.scheme()!="https"||!matches!(u.host_str(),Some("microsoft.com"|"www.microsoft.com"|"login.microsoftonline.com"))||!u.username().is_empty()||u.password().is_some(){return Err("Непроверенная ссылка Microsoft.".into())}
    let code=field(&v,"device_code")?;
    let user_code=field(&v,"user_code")?;
    let now=Instant::now();
    *lock=Some(Pending{client:client_id,code,expires:now+Duration::from_secs(expires),next:now+Duration::from_secs(interval),interval:Duration::from_secs(interval)});
    Ok(Device{user_code,verification_uri,interval,expires_in:expires})
}
#[tauri::command]
pub async fn cancel_microsoft(state:State<'_,AuthState>)->Result<()>{*state.inner().0.lock().await=None;Ok(())}
async fn xbox_profile(token:&str)->Result<Account>{
    let c=http()?;
    let x=json_response(c.post("https://user.auth.xboxlive.com/user/authenticate").json(&json!({
        "Properties":{"AuthMethod":"RPS","SiteName":"user.auth.xboxlive.com","RpsTicket":format!("d={token}")},
        "RelyingParty":"http://auth.xboxlive.com","TokenType":"JWT"
    })).send().await.map_err(error)?).await?;
    let xbl=field(&x,"Token")?;
    let xsts=json_response(c.post("https://xsts.auth.xboxlive.com/xsts/authorize").json(&json!({
        "Properties":{"SandboxId":"RETAIL","UserTokens":[xbl]},"RelyingParty":"rp://api.minecraftservices.com/","TokenType":"JWT"
    })).send().await.map_err(error)?).await?;
    let uhs=xsts["DisplayClaims"]["xui"][0]["uhs"].as_str().ok_or("Нет Xbox user hash.")?;
    let xsts_token=field(&xsts,"Token")?;
    let response=c.post("https://api.minecraftservices.com/authentication/login_with_xbox").json(&json!({"identityToken":format!("XBL3.0 x={uhs};{xsts_token}")})).send().await.map_err(error)?;
    if response.status().as_u16()==403{return Err("Minecraft Services не разрешил этот Client ID или аккаунт. Нужен одобренный доступ, проверь регистрацию приложения.".into())}
    let game=json_response(response).await?;
    let access=field(&game,"access_token")?;
    let ent=json_response(c.get("https://api.minecraftservices.com/entitlements/mcstore").bearer_auth(&access).send().await.map_err(error)?).await?;
    if !ent["items"].as_array().is_some_and(|items|items.iter().any(|v|matches!(v["name"].as_str(),Some("game_minecraft"|"product_minecraft")))){
        return Err("Владение Minecraft Java не подтверждено.".into())
    }
    let p=json_response(c.get("https://api.minecraftservices.com/minecraft/profile").bearer_auth(&access).send().await.map_err(error)?).await?;
    Ok(Account{id:field(&p,"id")?,name:field(&p,"name")?})
}
#[tauri::command]
pub async fn poll_microsoft(state:State<'_,AuthState>)->Result<Poll>{
    let mut lock=state.inner().0.lock().await;
    let p=lock.as_mut().ok_or("Сначала начни вход Microsoft.")?;
    let now=Instant::now();
    if now>=p.expires{*lock=None;return Err("Код истёк. Начни вход снова.".into())}
    if now<p.next{return Ok(Poll{status:"pending".into(),account:None,interval:p.interval.as_secs()})}
    p.next=now+p.interval;
    let response=http()?.post(format!("{AUTH}/token")).form(&[
        ("grant_type","urn:ietf:params:oauth:grant-type:device_code"),("client_id",p.client.as_str()),("device_code",p.code.as_str())
    ]).send().await.map_err(error)?;
    let status=response.status();
    let v:Value=response.json().await.map_err(|_|"Некорректный ответ Microsoft.")?;
    if !status.is_success(){
        match v["error"].as_str(){
            Some("authorization_pending")=>return Ok(Poll{status:"pending".into(),account:None,interval:p.interval.as_secs()}),
            Some("slow_down")=>{p.interval+=Duration::from_secs(5);p.next=Instant::now()+p.interval;return Ok(Poll{status:"pending".into(),account:None,interval:p.interval.as_secs()})},
            _=>{*lock=None;return Err(format!("Microsoft завершил вход: {}.",v["error"].as_str().unwrap_or("ошибка авторизации")))}
        }
    }
    let access=field(&v,"access_token")?;
    *lock=None;
    // Tokens are never sent to the WebView or persisted. This release only verifies a profile.
    let account=xbox_profile(&access).await?;
    Ok(Poll{status:"complete".into(),account:Some(account),interval:0})
}
#[cfg(test)]
mod tests{use super::*;#[test]fn client_id_validation(){assert!(valid_client("12345678-abcd-1234-abcd-123456789abc"));assert!(!valid_client("not-client-id"))}}
