const $=id=>document.getElementById(id);
const desktop=typeof window.__TAURI__?.core?.invoke==='function';
const invoke=(cmd,args={})=>{if(!desktop)return Promise.reject(new Error('Эта функция доступна в Windows-лаунчере.'));return window.__TAURI__.core.invoke(cmd,args)};
const initial={guests:[],activeGuest:'',profiles:[{id:'default',name:'Minecraft',version:'1.21.1',loader:'fabric',memoryGb:4}],selectedProfile:'default',servers:[],launcherExe:'',clientId:''};
let data=null, editing=null, microsoft=[], activeMS=null, flow=null, flowGeneration=0, saving=false, catalogGeneration=0;
const captions={home:'Главная',profiles:'Сборки',modrinth:'Modrinth',curseforge:'CurseForge',servers:'Серверы',accounts:'Аккаунты',settings:'Настройки'};
const activeProfile=()=>data.profiles.find(p=>p.id===data.selectedProfile);
const loaderName=v=>({vanilla:'Vanilla',fabric:'Fabric',forge:'Forge',neoforge:'NeoForge',quilt:'Quilt'}[v]||v);
function msg(id,s,err=false){const el=$(id);el.textContent=s;el.classList.toggle('error',err)}
function navigate(page){document.querySelectorAll('.page').forEach(e=>e.classList.toggle('active',e.id===page));document.querySelectorAll('.nav').forEach(e=>e.classList.toggle('active',e.dataset.page===page));$('page-title').textContent=captions[page]}
document.querySelectorAll('[data-page]').forEach(el=>el.addEventListener('click',()=>navigate(el.dataset.page)));
function el(tag,text='',className=''){const e=document.createElement(tag);e.textContent=text;e.className=className;return e}
function button(label,fn,primary=false){const b=el('button',label,primary?'primary':'secondary');b.type='button';b.addEventListener('click',fn);return b}
function item(title,detail,buttons,active=false){const e=el('article','','item'+(active?' active':''));e.append(el('h3',title),el('p',detail));const row=el('div','','button-row');row.append(...buttons);e.append(row);return e}
function describe(p){return p.version+' · '+loaderName(p.loader)+' · '+p.memoryGb+' ГБ'}
async function save(next){
 if(saving)throw new Error('Дождись сохранения.');saving=true;
 try{if(desktop)data=await invoke('save_data',{data:next});else{localStorage.setItem('viransky-v3-preview',JSON.stringify(next));data=next}render()}finally{saving=false}
}
function invalidateCatalog(){catalogGeneration++;for(const source of ['modrinth','curseforge']){$(source+'-results').replaceChildren();msg(source+'-message','Сборка изменена. Выполни поиск снова.')}}
async function selectProfile(id){if(id===data.selectedProfile)return;try{await save({...data,selectedProfile:id});invalidateCatalog()}catch(e){msg('profile-message',String(e),true)}}
function render(){
 if(!data)return;
 const account=activeMS?microsoft.find(a=>a.id===activeMS):null,nick=account?.name||data.activeGuest;
 $('identity').textContent=nick?(account?'Microsoft · ':'Гость · ')+nick:'Выбрать профиль';
 $('avatar').textContent=nick?nick[0].toUpperCase():'V';
 const p=activeProfile();$('home-profile').textContent=p.name;$('home-info').textContent=describe(p);
 const select=$('home-select');select.replaceChildren(...data.profiles.map(p=>{const o=el('option',p.name+' · '+p.version);o.value=p.id;return o}));select.value=p.id;
 document.querySelectorAll('.catalog-context').forEach(x=>x.textContent='Фильтр: '+p.name+' · '+describe(p));
 $('profile-list').replaceChildren(...data.profiles.map(p=>item(p.name,describe(p),[
  button('Выбрать',()=>selectProfile(p.id),p.id===data.selectedProfile),button('Изменить',()=>fillProfile(p)),button('Папка',()=>openFolder(p.id,'profile-message')),
  button('Удалить',async()=>{if(data.profiles.length===1){msg('profile-message','Нужна хотя бы одна сборка.',true);return}if(!confirm('Удалить профиль из списка? Файлы останутся на диске.'))return;try{const profiles=data.profiles.filter(x=>x.id!==p.id);await save({...data,profiles,selectedProfile:data.selectedProfile===p.id?profiles[0].id:data.selectedProfile});invalidateCatalog();if(editing===p.id)fillProfile(null)}catch(e){msg('profile-message',String(e),true)}})
 ],p.id===data.selectedProfile)));
 const a=$('account-list');a.replaceChildren(...data.guests.map(n=>item(n,'Локальный гостевой профиль',[
  button('Выбрать',async()=>{try{activeMS=null;await save({...data,activeGuest:n})}catch(e){msg('guest-message',String(e),true)}},!activeMS&&data.activeGuest===n),
  button('Удалить',async()=>{try{await save({...data,guests:data.guests.filter(g=>g!==n),activeGuest:data.activeGuest===n?'':data.activeGuest})}catch(e){msg('guest-message',String(e),true)}})
 ],!activeMS&&data.activeGuest===n)),...microsoft.map(m=>item(m.name,'Minecraft Java · проверено в этом сеансе',[
  button('Выбрать',()=>{activeMS=m.id;render()},activeMS===m.id),button('Удалить',()=>{microsoft=microsoft.filter(a=>a.id!==m.id);if(activeMS===m.id)activeMS=null;render()})
 ],activeMS===m.id)));
 if(!a.childNodes.length)a.append(el('p','Добавь гостя или войди через Microsoft.','muted'));
 const s=$('server-list');s.replaceChildren(...data.servers.map((v,i)=>item(v.name,v.address,[
  button('Копировать адрес',()=>copy(v.address,'server-message')),
  button('Удалить',async()=>{try{await save({...data,servers:data.servers.filter((_,n)=>i!==n)})}catch(e){msg('server-message',String(e),true)}})
 ])));if(!s.childNodes.length)s.append(el('p','Нет сохранённых серверов.','muted'))
}
async function copy(str,id){try{await navigator.clipboard.writeText(str);msg(id,'Скопировано: '+str)}catch{msg(id,'Скопируй вручную: '+str)}}
async function openFolder(id,where){try{await invoke('open_instance',{profileId:id})}catch(e){msg(where,String(e),true)}}
$('home-select').addEventListener('change',e=>selectProfile(e.target.value));
$('home-folder').addEventListener('click',()=>openFolder(activeProfile().id,'play-message'));
$('home-copy').addEventListener('click',async()=>{try{const p=activeProfile();const path=await invoke('instance_path',{profileId:p.id});await copy('Папка: '+path+'\nMinecraft: '+p.version+' · '+loaderName(p.loader)+'\nJVM: -Xmx'+p.memoryGb+'G','play-message')}catch(e){msg('play-message',String(e),true)}});
$('play').addEventListener('click',async()=>{if(!data)return;if(!data.activeGuest&&!activeMS){navigate('accounts');return}try{await invoke('open_game');msg('play-message','Открыт официальный лаунчер. Профиль игры и аккаунт выбери в нём.')}catch(e){msg('play-message',String(e),true)}});
function fillProfile(p){editing=p?.id||null;$('profile-heading').textContent=p?'Изменить сборку':'Новая сборка';$('profile-name').value=p?.name||'';$('game-version').value=p?.version||'1.21.1';$('loader').value=p?.loader||'fabric';$('memory').value=p?.memoryGb||4}
$('new-profile').addEventListener('click',()=>fillProfile(null));
$('profile-form').addEventListener('submit',async e=>{e.preventDefault();if(!data)return;const p={id:editing||crypto.randomUUID(),name:$('profile-name').value.trim(),version:$('game-version').value.trim(),loader:$('loader').value,memoryGb:Number($('memory').value)};try{await save({...data,profiles:editing?data.profiles.map(x=>x.id===editing?p:x):[...data.profiles,p],selectedProfile:p.id});fillProfile(p);invalidateCatalog();msg('profile-message','Сборка сохранена.')}catch(e){msg('profile-message',String(e),true)}});
$('fetch-versions').addEventListener('click',async()=>{try{const v=await invoke('game_versions');$('versions').replaceChildren(...v.map(x=>{const o=el('option');o.value=x;return o}));msg('profile-message','Получено версий: '+v.length)}catch(e){msg('profile-message',String(e),true)}});
$('guest-form').addEventListener('submit',async e=>{e.preventDefault();if(!data)return;const nick=$('guest-name').value.trim();if(!/^[A-Za-z0-9_]{3,16}$/.test(nick)){msg('guest-message','Ник: 3–16 латинских символов, цифры или _.',true);return}
try{const existing=data.guests.find(x=>x.toLowerCase()===nick.toLowerCase());activeMS=null;await save({...data,guests:existing?data.guests:[...data.guests,nick],activeGuest:existing||nick});$('guest-name').value='';msg('guest-message','Гость сохранён.')}catch(e){msg('guest-message',String(e),true)}});
$('server-form').addEventListener('submit',async e=>{e.preventDefault();if(!data)return;const name=$('server-name').value.trim(),address=$('server-address').value.trim();try{await save({...data,servers:[...data.servers,{name,address}]});e.target.reset();msg('server-message','Сервер добавлен.')}catch(e){msg('server-message',String(e),true)}});
$('settings-form').addEventListener('submit',async e=>{e.preventDefault();if(!data)return;try{await save({...data,launcherExe:$('launcher-exe').value.trim()});msg('settings-message','Настройки сохранены.')}catch(e){msg('settings-message',String(e),true)}});
function clearFlow(){flow=null;flowGeneration++;$('ms-device').hidden=true;$('ms-start').disabled=false}
async function poll(gen,interval){await new Promise(r=>setTimeout(r,interval*1000));if(!flow||gen!==flowGeneration)return;try{const r=await invoke('poll_microsoft');if(gen!==flowGeneration)return;if(r.status==='pending'){poll(gen,r.interval);return}const account=r.account;if(!account)throw Error('Профиль отсутствует.');microsoft=[...microsoft.filter(a=>a.id!==account.id),account];activeMS=account.id;clearFlow();render();msg('ms-message','Minecraft Java подтверждён: '+account.name)}catch(e){if(gen!==flowGeneration)return;clearFlow();msg('ms-message',String(e),true)}}
$('ms-start').addEventListener('click',async()=>{if(!data||flow)return;const id=$('ms-client').value.trim();if(!id){msg('ms-message','Укажи зарегистрированный Client ID приложения.',true);return}$('ms-start').disabled=true;const gen=++flowGeneration;try{await save({...data,clientId:id});flow=await invoke('begin_microsoft',{clientId:id});if(gen!==flowGeneration)return;$('ms-code').textContent=flow.userCode;$('ms-device').hidden=false;msg('ms-message','Ожидаем подтверждение в браузере…');poll(gen,flow.interval)}catch(e){clearFlow();msg('ms-message',String(e),true)}});
$('ms-open').addEventListener('click',async()=>{if(flow)try{await invoke('open_external',{url:flow.verificationUri})}catch(e){msg('ms-message',String(e),true)}});
$('ms-copy').addEventListener('click',()=>{if(flow)copy(flow.userCode,'ms-message')});
$('ms-cancel').addEventListener('click',async()=>{clearFlow();try{await invoke('cancel_microsoft');msg('ms-message','Вход отменён.')}catch(e){msg('ms-message',String(e),true)}});
async function search(source){
 if(!data)return;const id=data.selectedProfile,gen=++catalogGeneration;const list=$(source+'-results');list.replaceChildren();msg(source+'-message','Поиск…');
 try{
  const entries=await invoke('search_mods',{source,query:$(source+'-query').value,profileId:id,apiKey:source==='curseforge'?$('curse-key').value:null});
  if(gen!==catalogGeneration||id!==data.selectedProfile)return;
  for(const entry of entries){
   const card=el('article','','mod-card'),desc=el('div');desc.append(el('h3',entry.title),el('p',entry.description),el('p','Загрузок: '+Number(entry.downloads).toLocaleString('ru-RU')));
   const actions=el('div','','button-row');
   if(source==='modrinth'){
    const install=button('Установить',async()=>{install.disabled=true;try{const r=await invoke('install_modrinth',{profileId:id,projectId:entry.id});msg(source+'-message',(r.already_installed?'Уже установлен: ':'Установлен: ')+r.filename+(r.required_dependencies?' · обязательных зависимостей: '+r.required_dependencies+' (проверь вручную)':''))}catch(e){msg(source+'-message',String(e),true)}finally{install.disabled=false}},true);actions.append(install)
   }
   actions.append(button('Страница',async()=>{try{await invoke('open_external',{url:entry.url})}catch(e){msg(source+'-message',String(e),true)}}));
   card.append(desc,actions);list.append(card)
  }
  msg(source+'-message',entries.length?'Найдено: '+entries.length:'Совместимых модов не найдено.')
 }catch(e){if(gen===catalogGeneration)msg(source+'-message',String(e),true)}
}
for(const source of ['modrinth','curseforge'])$(source+'-search').addEventListener('submit',e=>{e.preventDefault();search(source)});
async function init(){try{data=desktop?await invoke('load_data'):{...initial,...JSON.parse(localStorage.getItem('viransky-v3-preview')||'{}')};$('launcher-exe').value=data.launcherExe;$('ms-client').value=data.clientId;render()}catch(e){msg('play-message',String(e),true)}}
init();
