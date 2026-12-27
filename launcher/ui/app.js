const $ = id => document.getElementById(id);
const desktop = typeof window.__TAURI__?.core?.invoke === 'function';
const native = (cmd,args) => window.__TAURI__.core.invoke(cmd,args);
const defaults = {distributionUrl:'https://raw.githubusercontent.com/defarck/viransky-github/main/launcher/distribution/',guestNick:'',gameDir:'C:\\Games\\Viransky',launcherExe:'',memoryGb:4};
let settings = null, busy = false, report = null;
function msg(id,text,error=false){const el=$(id);el.textContent=text;el.classList.toggle('error',error)}
function navigate(page){
  if(!['home','account','settings'].includes(page)) page='home';
  document.querySelectorAll('.page').forEach(el=>el.classList.toggle('active',el.id===page));
  document.querySelectorAll('.nav').forEach(el=>el.classList.toggle('active',el.dataset.page===page));
  $('page-title').textContent={home:'Главная',account:'Профиль',settings:'Настройки'}[page];
}
document.querySelectorAll('[data-page]').forEach(el=>el.addEventListener('click',()=>navigate(el.dataset.page)));
document.querySelector('.brand').addEventListener('click',e=>{e.preventDefault();navigate('home')});
function refresh(){
  const nick=settings?.guestNick;
  $('identity').textContent=nick||'Гость · указать ник';
  $('avatar').textContent=nick?nick[0].toUpperCase():'V';
  $('play').disabled=busy||!desktop||!settings;
  $('open-only').disabled=busy||!desktop||!settings;
  $('check').disabled=busy||!desktop||!settings;
  $('install').disabled=busy||!desktop||!settings;
  $('guest-save').disabled=busy||!settings;
  $('launch-detail').textContent=!desktop?'Предпросмотр интерфейса. Запуск доступен в Windows-приложении.':!nick?'Укажи гостевой ник.':'Гость '+nick+' · «Играть» проверит и обновит сборку.';
}
async function save(next){
  if(desktop) settings=await native('save_settings',{settings:next});
  else {localStorage.setItem('viransky-guest-0.2',JSON.stringify(next));settings=next}
}
$('guest-form').addEventListener('submit',async e=>{
  e.preventDefault(); if(busy||!settings)return;
  const nick=$('username').value.trim();
  if(!/^[A-Za-z0-9_]{3,16}$/.test(nick)){msg('guest-message','Ник: 3–16 латинских символов, цифры или _.',true);return}
  busy=true;refresh();
  try{await save({...settings,guestNick:nick});msg('guest-message','Ник сохранён.');navigate('home')}
  catch(e){msg('guest-message',String(e.message||e),true)}
  finally{busy=false;refresh()}
});
function showMemory(){
  $('memory-value').textContent=$('memory').value+' ГБ';
  $('jvm').textContent='Укажи этот параметр JVM в профиле Fabric: -Xmx'+$('memory').value+'G';
}
function updateSettingsUI(){
  $('service').value=settings.distributionUrl;$('game-dir').value=settings.gameDir;
  $('launcher-exe').value=settings.launcherExe;$('memory').value=settings.memoryGb;
  $('username').value=settings.guestNick;showMemory()
}
$('memory').addEventListener('input',showMemory);
$('settings-form').addEventListener('submit',async e=>{
  e.preventDefault(); if(busy||!settings)return;
  busy=true;refresh();
  try{
    await save({...settings,distributionUrl:$('service').value.trim(),gameDir:$('game-dir').value.trim(),launcherExe:$('launcher-exe').value.trim(),memoryGb:Number($('memory').value)});
    report=null;setBuild('Не проверена','Проверь, опубликована ли сборка проекта.',0);updateSettingsUI();msg('settings-message','Настройки сохранены.')
  }catch(e){msg('settings-message',String(e.message||e),true)}
  finally{busy=false;refresh()}
});
$('copy-profile').addEventListener('click',async ()=>{
  const data='Папка игры: '+$('game-dir').value+'\nПараметр JVM: -Xmx'+$('memory').value+'G';
  try{await navigator.clipboard.writeText(data);msg('settings-message','Параметры скопированы.')}
  catch{msg('settings-message',data)}
});
function setBuild(status,detail,progress,kind=''){
  $('build-status').textContent=status;$('build-status').className='status '+kind;
  $('build-detail').textContent=detail;
  if(progress===null)$('progress').removeAttribute('value');else $('progress').value=progress;
}
async function inspect(install){
  if(busy||!desktop||!settings)return;
  busy=true;refresh();setBuild(install?'Загрузка…':'Проверка…','Проверка HTTPS-манифеста и SHA-256…',null);
  try{
    report=await native('inspect_install',{install});
    const ready=report.verified===report.total;
    setBuild(ready?'Готова':'Требуется установка','Версия '+report.version+' · проверено '+report.verified+' из '+report.total+' файлов.',report.verified/report.total,ready?'ok':'warn')
  }catch(e){report=null;setBuild('Недоступна',String(e.message||e),0,'warn')}
  finally{busy=false;refresh()}
}
$('check').addEventListener('click',()=>inspect(false));
$('install').addEventListener('click',()=>inspect(true));
async function play(update){
  if(busy||!desktop||!settings)return;
  if(!settings.guestNick){navigate('account');$('username').focus();return}
  busy=true;refresh();
  $('launch-detail').textContent=update?'Проверка и обновление сборки перед запуском…':'Открываем установленный Minecraft Launcher…';
  if(update)setBuild('Проверка…','Проверка и установка файлов…',null);
  let detail;
  try{
    await native('open_minecraft',{update});
    detail='Запущен Minecraft Launcher. Выбери установленный профиль Fabric CSC.';
    if(update)setBuild('Проверена','Все файлы опубликованного манифеста проверены.',1,'ok')
  }catch(e){
    detail=String(e.message||e);
    if(update)setBuild('Запуск не завершён',detail,0,'warn')
  }finally{busy=false;refresh();$('launch-detail').textContent=detail}
}
$('play').addEventListener('click',()=>play(true));
$('open-only').addEventListener('click',()=>play(false));
async function init(){
  try{
    settings=desktop?await native('get_settings'):{...defaults,...JSON.parse(localStorage.getItem('viransky-guest-0.2')||'{}')};
    updateSettingsUI();refresh()
  }catch(e){navigate('settings');msg('settings-message',String(e.message||e),true)}
}
init();
