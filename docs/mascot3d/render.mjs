// Renders Zuno's 3D poses with an installed Edge or Chrome.
//   node docs/mascot3d/render.mjs <output folder> [size] [samples] [only these poses, comma separated]
import {spawn} from 'node:child_process'; import fs from 'node:fs'; import os from 'node:os'; import path from 'node:path'; import {fileURLToPath,pathToFileURL} from 'node:url';
import {poses} from './poses.mjs';
const here=path.dirname(fileURLToPath(import.meta.url)),[,,out,size='320',spp='160',only]=process.argv;
if(!out){console.error('Give an output folder');process.exit(1)}
const exe=['C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe','C:/Program Files/Google/Chrome/Application/chrome.exe','/Applications/Google Chrome.app/Contents/MacOS/Google Chrome','/usr/bin/google-chrome'].find(p=>fs.existsSync(p));
const profile=fs.mkdtempSync(path.join(os.tmpdir(),'zuno3d-')),sleep=t=>new Promise(r=>setTimeout(r,t));
const p=spawn(exe,['--headless=new','--remote-debugging-port=0',`--user-data-dir=${profile}`,'--no-first-run','--ignore-gpu-blocklist',pathToFileURL(path.join(here,'scene.html')).href],{stdio:'ignore'});
try{let port;for(let i=0;i<50&&!port;i++){await sleep(200);try{port=fs.readFileSync(path.join(profile,'DevToolsActivePort'),'utf8').split('\n')[0]}catch{}}
let t;for(let i=0;i<40&&!t;i++){try{t=(await(await fetch(`http://127.0.0.1:${port}/json`)).json()).find(x=>x.url.includes('scene.html'))}catch{}if(!t)await sleep(200)}
const ws=new WebSocket(t.webSocketDebuggerUrl);await new Promise(r=>ws.onopen=r);let n=0;const w=new Map();ws.onmessage=m=>{const d=JSON.parse(m.data);if(d.id)w.get(d.id)?.(d.result??d)};
const ev=e=>new Promise(r=>{const id=++n;w.set(id,r);ws.send(JSON.stringify({id,method:'Runtime.evaluate',params:{expression:e,awaitPromise:true,returnByValue:true}}))});
for(let i=0;i<50&&(await ev('typeof render')).result?.value!=='function';i++)await sleep(100);
console.log('GPU:',(await ev('gpu')).result?.value);fs.mkdirSync(out,{recursive:true});
for(const [name,pose] of Object.entries(poses)){if(only&&!only.split(',').some(o=>o.endsWith('*')?name.startsWith(o.slice(0,-1)):o===name))continue;const at=Date.now(),r=await ev(`render(${JSON.stringify(pose)},${+size},${+spp})`);
 if(!r.result?.value){console.error(name,r.exceptionDetails?.exception?.description??r);process.exitCode=1;break}
 fs.writeFileSync(path.join(out,name+'.png'),Buffer.from(r.result.value.split(',')[1],'base64'));console.log(name,((Date.now()-at)/1000).toFixed(1)+'s')}
ws.send(JSON.stringify({id:++n,method:'Browser.close'}));await sleep(500);
}finally{p.kill();try{fs.rmSync(profile,{recursive:true,force:true,maxRetries:5,retryDelay:200})}catch{}}
