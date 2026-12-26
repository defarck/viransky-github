const $ = id => document.getElementById(id);
const desktop = typeof window.__TAURI__?.core?.invoke === 'function';
const native = (cmd,args) => window.__TAURI__.core.invoke(cmd,args);
let settings, session = null, report = null, action = 'login', busy = false;
const defaults = {serviceUrl:'http://127.0.0.1:8765',gameDir:'C:\\Games\\Viransky',launcherExe:'',memoryGb:4};

async function api(path, body, token) {
  const headers = {};
  if (body) headers['Content-Type']='application/json';
  if (token) headers.Authorization='Bearer '+token;
  const r = await fetch(path,{method:body?'POST':'GET',headers,body:body&&JSON.stringify(body)});
  const data = await r.json();
  if (!r.ok) throw new Error(data.error || 'Ошибка сервиса.');
  return data;
}
async function account(kind, username, password, token) {
  if (desktop) return native('account_request',{action:kind,username:username||null,password:password||null,token:token||null});
  return api('/api/'+kind,kind==='me'?undefined:kind==='logout'?{}:{username,password},token);
}
function msg(id,text,error=false) { const el=$(id); el.textContent=text; el.classList.toggle('error',error); }
function navigate(page) {
  if (!['home','account','settings'].includes(page)) page='home';
  document.querySelectorAll('.page').forEach(el=>el.classList.toggle('active',el.id===page));
  document.querySelectorAll('.nav').forEach(el=>el.classList.toggle('active',el.dataset.page===page));
  $('page-title').textContent={home:'Главная',account:'Аккаунт',settings:'Настройки'}[page];
}
document.querySelectorAll('[data-page]').forEach(el=>el.addEventListener('click',()=>navigate(el.dataset.page)));
document.querySelector('.brand').addEventListener('click',e=>{e.preventDefault();navigate('home')});
function refreshAccount() {
  const name = session?.username;
  $('identity').textContent=name||'Войти в Viransky';
  $('avatar').textContent=name?name[0].toUpperCase():'V';
  $('guest').hidden=!!name; $('signed-in').hidden=!name;
  if(name){$('profile-name').textContent=name;$('profile-avatar').textContent=name[0].toUpperCase();}
  refreshPlay();
}
function authTab(mode) {
  action=mode;
  $('login-tab').classList.toggle('selected',mode==='login');
  $('register-tab').classList.toggle('selected',mode==='register');
  $('auth-title').textContent=mode==='login'?'С возвращением.':'Создай аккаунт.';
  $('auth-submit').textContent=mode==='login'?'Войти':'Зарегистрироваться';
  $('password').autocomplete=mode==='login'?'current-password':'new-password';
  msg('auth-message','');
}
$('login-tab').addEventListener('click',()=>authTab('login'));
$('register-tab').addEventListener('click',()=>authTab('register'));
$('auth-form').addEventListener('submit',async e=>{
  e.preventDefault(); $('auth-submit').disabled=true; msg('auth-message','Подключение…');
  try {
    const data=await account(action,$('username').value,$('password').value);
    if(typeof data.token!=='string'||typeof data.username!=='string') throw new Error('Некорректный ответ авторизации.');
    session=data; $('auth-form').reset(); msg('auth-message',''); refreshAccount(); navigate('home');
  } catch(e){msg('auth-message',String(e.message||e),true)}
  finally{$('auth-submit').disabled=false;}
});
$('logout').addEventListener('click',async ()=>{
  $('logout').disabled=true;
  try{await account('logout',null,null,session?.token);msg('logout-message','');}
  catch{msg('auth-message','Сервис недоступен. Локальная сессия завершена; серверная истечёт автоматически.',true)}
  finally{session=null;$('logout').disabled=false;refreshAccount()}
});
function updateSettingsUI(){
  $('service').value=settings.serviceUrl;$('game-dir').value=settings.gameDir;
  $('launcher-exe').value=settings.launcherExe;$('memory').value=settings.memoryGb;
  $('auth-endpoint').textContent=desktop?'Сервис: '+settings.serviceUrl:'Локальный режим разработки · '+location.host;
  if(!desktop) $('service').readOnly=true;
  showMemory();
}
function showMemory(){
  $('memory-value').textContent=$('memory').value+' ГБ';
  $('jvm').textContent='Укажи этот параметр JVM в профиле Fabric: -Xmx'+$('memory').value+'G';
}
$('memory').addEventListener('input',showMemory);
$('settings-form').addEventListener('submit',async e=>{
  e.preventDefault();
  if(busy){msg('settings-message','Дождись завершения проверки.',true);return}
  const next={serviceUrl:$('service').value.trim(),gameDir:$('game-dir').value.trim(),launcherExe:$('launcher-exe').value.trim(),memoryGb:Number($('memory').value)};
  try{
    if(desktop){
      const changed=next.serviceUrl!==settings.serviceUrl;
      settings=await native('save_settings',{settings:next});
      if(changed){ session=null; refreshAccount(); }
    }else{settings=next;localStorage.setItem('viransky-settings',JSON.stringify(next))}
    updateSettingsUI(); report=null;resetBuild();refreshPlay();msg('settings-message','Настройки сохранены.');
  }catch(e){msg('settings-message',String(e.message||e),true)}
});
$('copy-profile').addEventListener('click',async ()=>{
  const data='Папка игры: '+$('game-dir').value+'\nПараметр JVM: -Xmx'+$('memory').value+'G';
  try{await navigator.clipboard.writeText(data);msg('settings-message','Параметры скопированы.')}
  catch{msg('settings-message',data)}
});
function resetBuild(){
  $('build-status').textContent='Не проверена';$('build-status').className='status';
  $('build-detail').textContent='Проверь, опубликована ли сборка проекта.';
  $('progress').value=0;$('install').disabled=true;
}
function refreshPlay(){
  const ready=report&&report.total>0&&report.verified===report.total;
  $('install').disabled=busy||!desktop||!report||ready;
  $('check').disabled=busy||!settings;
  $('play').disabled=busy||!desktop||!ready||!session||!settings?.launcherExe;
  $('launch-detail').textContent=!desktop?'Предпросмотр: запуск игры доступен в приложении.':!session?'Войди в аккаунт проекта.':!ready?'Проверь и установи сборку.':!settings?.launcherExe?'Укажи путь к Minecraft Launcher в настройках.':'Сборка проверена. Выбери профиль Fabric в Minecraft Launcher.';
}
async function inspect(install){
  if(busy||!settings)return;
  busy=true;refreshPlay();$('build-status').textContent=install?'Загрузка…':'Проверка…';
  $('build-status').className='status';$('build-detail').textContent=install?'Загрузка и проверка SHA-256…':'Запрос манифеста сборки…';
  $('progress').removeAttribute('value');
  try{
    if(desktop){report=await native('inspect_install',{install})}
    else {const m=await api('/api/manifest');report={version:m.version,total:m.files.length,verified:0}}
    const ready=report.verified===report.total;
    $('build-status').textContent=ready?'Готова':desktop?'Требуется установка':'Опубликована';
    $('build-status').className='status '+(ready?'ok':'warn');
    $('build-detail').textContent=desktop?'Версия '+report.version+' · проверено '+report.verified+' из '+report.total+' файлов.':'Версия '+report.version+' · '+report.total+' файлов. Установка доступна в приложении.';
    $('progress').value=report.total?report.verified/report.total:0;
  }catch(e){
    report=null;$('build-status').textContent='Недоступна';$('build-status').className='status warn';
    $('build-detail').textContent=String(e.message||e);$('progress').value=0;
  }finally{busy=false;refreshPlay()}
}
$('check').addEventListener('click',()=>inspect(false));
$('install').addEventListener('click',()=>inspect(true));
$('play').addEventListener('click',async ()=>{
  if($('play').disabled)return;
  busy=true;refreshPlay();
  try{await native('open_minecraft');$('launch-detail').textContent='Официальный лаунчер открыт. Выбери профиль Fabric CSC.'}
  catch(e){$('launch-detail').textContent=String(e.message||e);}
  finally{busy=false;const current=$('launch-detail').textContent;refreshPlay();$('launch-detail').textContent=current}
});
async function init(){
  try {
    settings=desktop?await native('get_settings'):{...defaults,...JSON.parse(localStorage.getItem('viransky-settings')||'{}'),serviceUrl:location.origin};
    updateSettingsUI();refreshAccount();refreshPlay();
  }catch(e){navigate('settings');msg('settings-message',String(e.message||e),true)}
}
init();
