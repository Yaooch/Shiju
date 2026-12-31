'use strict'
// A hint to skip idle work, never a source of authorization. Do not store HTML or drafts.
const fs=require('node:fs')
const minute=60000
const cacheFile=home=>home+'/idle.json'
function readCache(home){
 try{return JSON.parse(fs.readFileSync(cacheFile(home),'utf8'))}catch{return null}
}
function recent(t,now,max){
 return Number.isSafeInteger(t)&&now>=t&&now-t<max
}
function rest(home,now){
 const c=readCache(home)
 if(c?.off!==true||!recent(c.checked,now,150000)||!recent(c.full,now,30*minute)||c.verify)return false
 // Never sleep through a pending receipt or a broken state file.
 try{
  const path=home+'/state.json'
  if(fs.existsSync(path)){
   const db=JSON.parse(fs.readFileSync(path,'utf8'))
   if(db.dirty||db.pending||db.issue)return false
  }
  return true
 }catch{return false}
}

// Runs inside a plain text Drive tab. Fetch only the configured private folder.
// Only return file metadata. Never evaluate scripts from the response.
async function metadata({folder,review,feed}){
 if(location.origin!=='https://drive.google.com'||location.pathname!=='/robots.txt')return null
 const r=await fetch('/drive/folders/'+encodeURIComponent(folder),{
  cache:'no-store',mode:'same-origin',redirect:'error',signal:AbortSignal.timeout(8000)
 })
 if(!r.ok)return null
 const html=await r.text()
 if(html.length>2500000)return null
 const s=html.replace(/\\x([a-f0-9]{2})/gi,(_,n)=>String.fromCharCode(parseInt(n,16)))
   .replace(/\\u([a-f0-9]{4})/gi,(_,n)=>String.fromCharCode(parseInt(n,16))).replaceAll('\\/','/')
 const re=/\["([\w-]+)",\["([\w-]+)"\],"([^"]{1,150})","text\/plain",([^\[]{1,180})\[/g
 const files=[]
 for(const m of s.matchAll(re)){
  const [,id,parent,name,fields]=m
  if(parent!==folder||!(id===review||id===feed||name==='04-手机审核.txt'||name==='05-手机回执.txt'))continue
  const a=fields.split(',')
  if(a.length!==11||a[10]!==''||!a.slice(5,7).every(x=>/^\d{13}$/.test(x))||
     +a[6]<+a[5]||!/^\d+$/.test(a[9]))return null
  files.push({id,name,modified:+a[6],bytes:+a[9]})
 }
 // Changes in the layout or an incomplete listing must trigger a normal check.
 const shown=Array.from(html.matchAll(/<tr\b[^>]*\bdata-id="([\w-]+)"/g),m=>m[1])
 if(!shown.includes(feed)||!shown.includes(review)||!files.every(f=>shown.includes(f.id)))return null
 if(html.includes('04-手机审核.txt')&&!files.some(f=>f.name==='04-手机审核.txt'))return null
 return files
}
function stamp(files,cfg,db){
 if(!Array.isArray(files))return null
 const orig=files.filter(f=>f.id===cfg.review&&f.name==='04-评论审核.txt')
 const phone=files.filter(f=>f.name==='04-手机审核.txt')
 const receipts=files.filter(f=>f.name==='05-手机回执.txt')
 if(orig.length!==1||!files.some(f=>f.id===cfg.feed)||phone.length!==receipts.length||phone.length>1)return null
 if(db.mobile&&(phone[0]?.id!==db.mobile.review||receipts[0]?.id!==db.mobile.receipts))return null
 return JSON.stringify([cfg.folder,cfg.feed,...orig,...phone,receipts[0]?.id])
}
function decide(prev,key,now){
 if(!key||!prev||key!==prev.key)return 'full'
 if(prev.verify||!recent(prev.full,now,(prev.off?30:10)*minute))return 'full'
 return prev.off?'off':'idle'
}
function settled(q,db,now){
 if(db.dirty||db.pending||db.issue||!q.items)return false
 return !Object.entries(q.items).some(([id,a])=>a?.op==='approve'&&a.tap===true&&
    a.at>=q.since&&now-a.at<24*60*minute&&!db.items[id])
}
async function check(home,page,cfg,db){
 const prev=readCache(home)
 const clear=()=>fs.rmSync(cacheFile(home),{force:true})
 if(db.dirty||db.pending||db.issue){clear();return null}
 let key
 try{
  await page.goto('https://drive.google.com/robots.txt',{timeout:8000})
  const {folder,review,feed}=cfg
  key=stamp(await page.evaluate(metadata,{folder,review,feed}),cfg,db)
 }catch{key=null}
 if(!key){clear();console.log('SHIJU_FALLBACK');return null}
 const now=Date.now()
 function save(obj){
  const file=cacheFile(home)
  fs.writeFileSync(file+'.tmp',JSON.stringify({...obj,checked:now}),{mode:0o600})
  fs.renameSync(file+'.tmp',file)
 }
 const action=decide(prev,key,now)
 if(action!=='full'){
  save(prev)
  return {skip:true,off:action==='off'}
 }
 clear()
 // After a change verify again on the next run in case the Drive preview lagged.
 return {remember(q,off){
  if(!off&&!settled(q,db,now))return
  save({key,off,full:now,verify:!!prev&&prev.key!==key})
 }}
}
module.exports={check,rest,stamp,settled,decide,metadata}
