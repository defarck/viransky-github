import { writeFileSync, mkdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
const dir = fileURLToPath(new URL('../src-tauri/icons/',import.meta.url));
mkdirSync(dir,{recursive:true});
const n=64, pixels=Buffer.alloc(n*n*4), mask=Buffer.alloc(n*8);
for(let y=0;y<n;y++)for(let x=0;x<n;x++){
  const k=((n-1-y)*n+x)*4, edge=Math.min(x,y,n-1-x,n-1-y);
  const a= x>11 && x<53 && y>13 && y<52 && (Math.abs(x-(13+(y-13)*.50))<6 || Math.abs(x-(51-(y-13)*.50))<6);
  pixels.set(a?[125,238,176,255]:[21,18,15,edge<3?0:255],k);
  if(edge<3) mask[(n-1-y)*8+(x>>3)]|=128>>(x%8);
}
const dib=Buffer.alloc(40);
dib.writeUInt32LE(40,0);dib.writeInt32LE(n,4);dib.writeInt32LE(n*2,8);dib.writeUInt16LE(1,12);dib.writeUInt16LE(32,14);dib.writeUInt32LE(pixels.length,20);
const icon=Buffer.alloc(22);icon.writeUInt16LE(1,2);icon.writeUInt16LE(1,4);icon[6]=n;icon[7]=n;icon.writeUInt16LE(1,10);icon.writeUInt16LE(32,12);icon.writeUInt32LE(dib.length+pixels.length+mask.length,14);icon.writeUInt32LE(22,18);
writeFileSync(dir+'icon.ico',Buffer.concat([icon,dib,pixels,mask]));
