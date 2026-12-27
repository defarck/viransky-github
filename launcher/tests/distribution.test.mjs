import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp,mkdir,writeFile,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createHash} from 'node:crypto';
import {buildManifest} from '../scripts/make-manifest.mjs';
test('static updater manifest hashes authorized files and rejects unsafe names',async t=>{
  const dir=await mkdtemp(join(tmpdir(),'viransky-dist-'));
  t.after(()=>rm(dir,{recursive:true,force:true}));
  const assets=join(dir,'assets');await mkdir(assets);
  await assert.rejects(buildManifest(dir,'0.23.0'));
  const contents=Buffer.from('test only');
  await writeFile(join(assets,'arena-core.jar'),contents);
  const m=await buildManifest(dir,'0.23.0');
  assert.deepEqual(m,{version:'0.23.0',gameVersion:'26.2',files:[{name:'arena-core.jar',size:contents.length,sha256:createHash('sha256').update(contents).digest('hex')}]});
  await writeFile(join(assets,'NUL.jar'),contents);
  await assert.rejects(buildManifest(dir,'0.23.0'));
});
