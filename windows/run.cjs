'use strict'
// Run as the signed-in Windows user. Scheduled Tasks must ignore overlapping runs.
const fs=require('node:fs'), path=require('node:path')
const {spawnSync}=require('node:child_process')
const home=__dirname.replaceAll('\\','/')
const mode=process.argv[2]
if(!['probe','run'].includes(mode))throw Error('Specify probe or run')
const probe=mode==='probe'
process.chdir(home)
const light=fs.existsSync('check.cjs')
if(!probe&&light&&require('./check.cjs').rest(home,Date.now())){
 console.log('SHIJU_REST')
 process.exit(0)
}
const ego=path.join(require('node:os').homedir(),'.local','share','ego','active_version_dir','ego-browser.exe')
function invoke(input){
 const result=spawnSync(ego,['nodejs'],{input,encoding:'utf8',windowsHide:true,timeout:180000})
 if(result.error||result.status!==0){
  fs.writeFileSync('error.log',[new Date().toISOString(),result.stdout,result.stderr,result.error].join('\n'))
  throw Error('Ego failed. Check private error.log')
 }
 return result.stdout
}
const source='const home='+JSON.stringify(home)+',probe='+probe+';\n'+
 (light?"const preflight=require(home+'/check.cjs').check;\n":'')+fs.readFileSync('worker.js','utf8')
for(let i=0;i<30;i++){
 const log=invoke(source)
 if(!log.includes('SHIJU_DONE'))throw Error('Worker did not finish')
 invoke('const task=await useTaskSpace("拾句 · 评论同步");await task.finish({keep:[]})')
 const status=log.split(/\r?\n/).filter(l=>/^(SHIJU_|READ_ONLY|DRIVE_OK)/.test(l)).join('\n')
 console.log(status)
 fs.writeFileSync(probe?'probe.log':'last.log',new Date().toISOString()+'\n'+status)
 if(probe||!status.includes('SHIJU_MORE'))break
 const wait=15000+Number(JSON.parse(fs.readFileSync('state.json','utf8')).last||0)-Date.now()
 if(wait>0)Atomics.wait(new Int32Array(new SharedArrayBuffer(4)),0,0,Math.min(15000,wait))
}
