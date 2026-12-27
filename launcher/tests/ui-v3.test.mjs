import {test} from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFile} from 'node:fs/promises';
import {randomUUID} from 'node:crypto';
class Element {
  constructor(){this.childNodes=[];this.events={};this.value='';this.textContent='';this.dataset={};this.classList={toggle(){}};}
  append(...nodes){this.childNodes.push(...nodes)}
  replaceChildren(...nodes){this.childNodes=nodes}
  addEventListener(n,f){this.events[n]=f}
  reset(){}
}
test('guest, separate profiles, server records and catalog use native bridge',async()=>{
 const nodes=new Map(),get=k=>{if(!nodes.has(k))nodes.set(k,new Element());return nodes.get(k)};
 const calls=[];
 let data={guests:[],activeGuest:'',profiles:[{id:'default',name:'Minecraft',version:'1.21.1',loader:'fabric',memoryGb:4}],selectedProfile:'default',servers:[],launcherExe:'',clientId:''};
 const context={document:{getElementById:get,querySelectorAll:()=>[],createElement:()=>new Element()},crypto:{randomUUID},navigator:{clipboard:{writeText:async()=>{}}},window:{__TAURI__:{core:{invoke:async(name,args)=>{calls.push([name,args]);if(name==='load_data')return data;if(name==='save_data'){data=args.data;return data}if(name==='search_mods')return [{id:'Sodium',title:'Sodium',description:'Test',downloads:1,url:'https://modrinth.com/mod/sodium'}];if(name==='open_game')return null;throw Error(name)}}}}};
 vm.runInNewContext(await readFile(new URL('../ui/app.js',import.meta.url),'utf8'),context);
 const flush=()=>new Promise(r=>setImmediate(r));await flush();
 const ev={preventDefault(){},target:{reset(){}}};
 get('guest-name').value='ArenaTester';await get('guest-form').events.submit(ev);
 assert.equal(data.activeGuest,'ArenaTester');
 get('profile-name').value='Fabric Test';get('game-version').value='1.21.1';get('loader').value='fabric';get('memory').value='6';
 await get('profile-form').events.submit(ev);
 assert.equal(data.profiles.length,2);assert.equal(data.profiles[1].memoryGb,6);
 get('server-name').value='Example';get('server-address').value='example.org:25565';await get('server-form').events.submit(ev);
 assert.equal(data.servers[0].address,'example.org:25565');
 get('modrinth-query').value='sodium';get('modrinth-search').events.submit(ev);await flush();
 assert.equal(get('modrinth-results').childNodes.length,1);
 assert.equal(calls.find(x=>x[0]==='search_mods')[1].profileId,data.selectedProfile);
 await get('play').events.click();assert.equal(calls.at(-1)[0],'open_game');
 assert(!calls.some(x=>x[0]==='account_request'));
});
