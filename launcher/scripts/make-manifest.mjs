// Developer-side publishing helper; not needed by players.
import {createHash} from 'node:crypto';
import {readdir,readFile,writeFile,stat} from 'node:fs/promises';
import {resolve,join} from 'node:path';
import {pathToFileURL} from 'node:url';
const max=256*1024*1024;
export async function buildManifest(directory,version){
  if(typeof version!=='string'||!version.trim()) throw Error('Specify a CSC release version.');
  const assets=join(directory,'assets');
  const names=(await readdir(assets,{withFileTypes:true})).filter(e=>e.isFile()&&e.name.endsWith('.jar')).map(e=>e.name).sort();
  if(!names.length||names.length>128) throw Error('Supply 1–128 authorized mod JARs in assets/.');
  const keys=new Set(), files=[];
  for(const name of names){
    const key=name.toLowerCase();
    if(!/^[A-Za-z0-9_-][A-Za-z0-9._-]*\.jar$/.test(name)||name.length>100||/^(con|prn|aux|nul|com[0-9]|lpt[0-9])\./i.test(name)||keys.has(key)) throw Error('Invalid/duplicate mod name: '+name);
    keys.add(key);
    const path=join(assets,name), info=await stat(path);
    if(info.size<1||info.size>max)throw Error('Invalid file size: '+name);
    const bytes=await readFile(path);
    files.push({name,size:bytes.length,sha256:createHash('sha256').update(bytes).digest('hex')});
  }
  return {version,gameVersion:'26.2',files};
}
if(process.argv[1]&&import.meta.url===pathToFileURL(resolve(process.argv[1])).href){
  const folder=resolve(process.argv[3]||'distribution');
  const manifest=await buildManifest(folder,process.argv[2]);
  await writeFile(join(folder,'manifest.json'),JSON.stringify(manifest,null,2)+'\n');
  console.log('Published manifest for '+manifest.files.length+' mod files.');
}
