import fs from 'node:fs/promises';
import path from 'node:path';
import os from 'node:os';
import {fileURLToPath} from 'node:url';
import {spawnSync} from 'node:child_process';
import {createHash} from 'node:crypto';
const dir=path.dirname(fileURLToPath(import.meta.url));
const jar=process.env.JAVA_HOME?path.join(process.env.JAVA_HOME,'bin',process.platform==='win32'?'jar.exe':'jar'):'jar';
const version=(await fs.readFile(path.join(dir,'gradle.properties'),'utf8')).match(/^mod_version=(.+)$/m)[1].trim();
const results=[];
for(const side of ['client','server']){
 const file=path.join(dir,'build','libs','supernovaveil-fabric-1.21.1-'+version+'-'+side+'.jar');
 const temp=await fs.mkdtemp(path.join(os.tmpdir(),'nova-audit-'));
 const r=spawnSync(jar,['xf',file],{cwd:temp,encoding:'utf8'});if(r.status!==0)throw new Error(r.stderr);
 const m=JSON.parse(await fs.readFile(path.join(temp,'fabric.mod.json'),'utf8'));
 if(m.id!=='supernovaveil'||m.environment!==side)throw new Error('Wrong metadata '+side);
 if(side==='server'&&(m.depends.veil||m.entrypoints.client))throw new Error('Client dependency in server');
 async function walk(d){let a=[];for(const e of await fs.readdir(d,{withFileTypes:true})){const f=path.join(d,e.name);if(e.isDirectory())a.push(...await walk(f));else a.push(f)}return a;}
 const entries=await walk(temp);for(const f of entries.filter(f=>f.endsWith('.class'))){const b=await fs.readFile(f);if(b.readUInt16BE(6)>65)throw new Error('Requires newer than Java 21: '+f);if(side==='server'&&(/foundry\/veil|net\/minecraft\/client/.test(b.toString('latin1'))||f.includes(path.sep+'client'+path.sep)))throw new Error('Client class in server: '+f);}
 if(side==='server'&&entries.some(f=>f.includes(path.sep+'assets'+path.sep)))throw new Error('Assets in server');
 if(side==='client'){const sounds=JSON.parse(await fs.readFile(path.join(temp,'assets/supernovaveil/sounds.json'),'utf8'));for(const key of ['idle_hum','colapso','explosion','music']){if(!sounds[key])throw new Error('Missing sound '+key);const audio=await fs.readFile(path.join(temp,'assets/supernovaveil/sounds',key+'.ogg'));if(audio.subarray(0,4).toString()!=='OggS'||!audio.includes(Buffer.from('vorbis')))throw new Error('Not Ogg Vorbis '+key);}}
 results.push({side,classes:entries.filter(f=>f.endsWith('.class')).length,sha256:createHash('sha256').update(await fs.readFile(file)).digest('hex')});
 if(!path.resolve(temp).startsWith(path.resolve(os.tmpdir())+path.sep+'nova-audit-'))throw new Error('Unexpected temporary audit directory');
 await fs.rm(temp,{recursive:true,force:true});
}
console.log(JSON.stringify({passed:true,results},null,2));
