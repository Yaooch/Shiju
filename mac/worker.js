// Executed by Ego Lite. The launcher supplies a private directory and read-only probe flag.
const fs=require('fs')
const config=JSON.parse(fs.readFileSync(home+'/config.json','utf8'))
const {select,enabled}=require(home+'/queue.cjs')
const name='拾句 · 评论同步'
const existing=(await listTaskSpaces()).find(s=>s.name===name)
if(existing&&existing.ownership!=='agent') throw Error('Task space in use')
const task=existing?await useTaskSpace(name):await createTaskSpace(name)
const page=task.page('p1')
const path=home+'/state.json'
const db=fs.existsSync(path)?JSON.parse(fs.readFileSync(path,'utf8')):{items:{}}
function save(){
 fs.writeFileSync(path+'.tmp',JSON.stringify(db),{mode:0o600})
 fs.renameSync(path+'.tmp',path)
}
async function visit(p,url){
 try{await p.goto(url)}catch(e){
  if(e.name!=='PageNavigationTimeoutError'||!await p.evaluate(u=>location.origin+location.pathname===u,url.split('?')[0]))throw e
 }
}
async function read(type,p=page){
 const url='https://drive.google.com/file/d/'+config[type]+'/view'
 await visit(p,url+'?ts='+Date.now())
 await p.waitForSelector('pre',{timeout:12000})
 const value=await p.evaluate(()=>JSON.parse(document.querySelector('pre').textContent))
 if(value.type!==type)throw Error('Unexpected Drive file')
 return value
}
// A phone can only see Drive files granted to its own OAuth project.
// Pin a complete pair in the configured folder, even if Drive previews lag.
const mobileNames=['04-手机审核.txt','05-手机回执.txt']
function useMobile(pair){
 config.review=pair.review
 config.receipts=pair.receipts
}
async function discoverMobile(){
 await visit(page,'https://drive.google.com/drive/folders/'+config.folder)
 await page.waitForSelector('tr[data-id="'+config.feed+'"]')
 const rows=await page.evaluate(()=>[...document.querySelectorAll('tr[data-id]')].map(r=>
   [r.dataset.id,r.innerText.split('\n')[0].trim()]))
 const ids=mobileNames.map(n=>rows.filter(r=>r[1]===n).map(r=>r[0]))
 if(ids.some(list=>list.length>1))throw Error('Duplicate mobile files')
 if(ids.some(list=>!list.length))return null
 const pair={review:ids[0][0],receipts:ids[1][0]}
 if(!Object.values(pair).every(id=>/^[A-Za-z0-9_-]{10,160}$/.test(id)))throw Error('Invalid file ID')
 useMobile(pair)
 const q=await read('review'), r=await read('receipts')
 if(q.source!==config.feed||r.source!==config.feed||q.receipts!==pair.receipts||!r.items||!q.items)
   throw Error('Mobile pair does not match this feed')
 if(!probe){db.mobile=pair;save()}
 return q
}
async function receipt(){
 const cfg=config, filename=db.mobile?mobileNames[1]:'05-评论回执.txt', output=home+'/'+filename
 const checked=Date.now()
 db.pending=checked;save()
 fs.writeFileSync(output,JSON.stringify({type:'receipts',source:config.feed,items:db.items,checked,issue:db.issue,pausedAt:db.pausedAt}),{mode:0o600})
 await visit(page,'https://drive.google.com/drive/folders/'+cfg.folder)
 const row='tr[data-id="'+cfg.receipts+'"]'
 await page.waitForSelector(row)
 await page.hover(row)
 await page.waitForFunction(s=>[...document.querySelectorAll(s+' [aria-label^="更多操作"]')].some(x=>x.offsetWidth),row)
 await page.evaluate(s=>Array.from(document.querySelectorAll(s+' [aria-label^="更多操作"]')).filter(x=>x.offsetWidth).pop().click(),row)
 await page.waitForSelector('role:menuitem[name="文件信息"]')
 await page.hover('role:menuitem[name="文件信息"]')
 await page.waitForSelector('role:menuitem[name="管理版本"]')
 await page.click('role:menuitem[name="管理版本"]')
 await page.waitForFunction(()=>[...document.querySelectorAll('[role=dialog] [role=button]')].some(b=>b.innerText.trim()==='上传新版本'&&b.ariaDisabled!=='true'),undefined,{timeout:20000})
 if(!await page.evaluate(n=>[...document.querySelectorAll('[role=dialog]')].some(d=>d.innerText.includes(n)),filename))throw Error('wrong file')
 const chooser=page.waitForFileChooser({timeout:8000})
 await page.click("text=上传新版本")
 await (await chooser).setFiles(output)
 await page.waitForFunction(()=>document.querySelectorAll('[role=dialog] [role=listitem]').length>1,undefined,{timeout:12000}).catch(()=>{})
 // The Drive preview can briefly lag behind a successful upload.
 for (const delay of [3500,5000,10000]){
  await new Promise(resolve=>setTimeout(resolve,delay))
  if((await read('receipts')).checked===checked){
   delete db.pending;db.dirty=false;save();return
  }
 }
 console.log('SHIJU_VERIFY_NEXT')
}
function record(w,state,attempted=false){
 const at=Date.now()
 db.items[w.id]={state,at,attempted,lane:w.lane}
 if(attempted)db.last=at
 db.dirty=true;save()
}
async function checkTarget(p,w) {
 return p.evaluate(({id,u,account})=>{
  const expected=('/'+u+'/status/'+id).toLowerCase()
  if(location.origin!=='https://x.com'||location.pathname.toLowerCase()!==expected||
    document.querySelector('[data-testid=AppTabBar_Profile_Link]')?.pathname.toLowerCase()!=='/'+account.toLowerCase()||
    document.querySelector('[role=dialog]'))return 'stop'
  const posts=[...document.querySelectorAll('article[data-testid=tweet]')]
  const link=a=>a.querySelector('time')?.closest('a')?.pathname.toLowerCase()
  if(!posts.some(a=>link(a)===expected))return 'blocked'
  if(posts.some(a=>link(a)?.startsWith('/'+account.toLowerCase()+'/status/')))return 'duplicate'
  return document.querySelectorAll('[data-testid=tweetTextarea_0]').length===1?'ready':'blocked'
 },{...w,account:config.account})
}
async function run(){
 const gate=!probe&&typeof preflight==='function'?await preflight(home,page,config,db):null
 if(gate?.skip){console.log(gate.off?'SHIJU_IDLE_OFF':'SHIJU_IDLE');return}
 if(db.mobile)useMobile(db.mobile)
 let q=await read('review')
 if(!db.mobile&&!db.dirty&&!enabled(q)){
  const mobile=await discoverMobile()
  if(mobile)q=mobile
 }
 if(db.mobile&&(q.source!==config.feed||q.receipts!==config.receipts))throw Error('Mobile pairing changed')
 if(!probe&&!enabled(q)&&!db.dirty){gate?.remember(q,true);console.log('SHIJU_OFF');return}
 const prev=await read('receipts')
 if((q.source&&q.source!==config.feed)||(q.receipts&&q.receipts!==config.receipts)||
    (prev.source&&prev.source!==config.feed))throw Error('File pairing changed')
 if(!prev.items||!q.items)throw Error('Invalid queue')
 if(!probe&&db.dirty&&db.pending){
  if(prev.checked===db.pending){
   delete db.pending;db.dirty=false;save()
  }else if(Date.now()-db.pending<120000){
   console.log('SHIJU_VERIFY_NEXT');return
  }
 }
 const feed=await read('feed')
 if(!Array.isArray(feed.rows)||feed.rows.length>800)throw Error('Invalid feed')
 if(probe){
  console.log('DRIVE_OK',enabled(q)?'manual':'off',feed.rows.length)
  const r=feed.rows.find(a=>/^\w{1,15}$/.test(a[1])&&/^\d{10,20}$/.test(a[0]))
  if(!r)throw Error('No source for read-only check')
  await visit(page,'https://x.com/'+r[1]+'/status/'+r[0])
  await page.waitForSelector('[data-testid=tweetTextarea_0]')
  console.log('READ_ONLY',q.mode,feed.rows.length,await checkTarget(page,{id:r[0],u:r[1]}))
  return
 }
 db.items={...prev.items,...db.items}
 for(const [id,a] of Object.entries(db.items))if(a.at<Date.now()-7*86400000)delete db.items[id]
 if(db.dirty){await receipt();return}
 if(!enabled(q)||db.issue&&q.since===db.pausedAt)return
 if(db.issue){db.issue=false;db.dirty=true}
 const list=select(db,q,feed.rows,Date.now())
 save()
 if(!list.length){
  if(db.dirty)await receipt()
  else gate?.remember(q,false)
  return
 }
 const w=list[0], x=await task.newPage()
 try{
  await visit(x,'https://x.com/'+w.u+'/status/'+w.id)
  await x.waitForSelector('[data-testid=tweetTextarea_0]',{timeout:9000}).catch(()=>{})
  const result=await checkTarget(x,w)
  if(result==='stop')throw Error('Check account')
  if(result!=='ready'){record(w,result);if(list.length>1)console.log('SHIJU_MORE');return}
  const input='[data-testid=tweetTextarea_0]'
  if(await x.evaluate(()=>document.querySelector('[data-testid=tweetTextarea_0]').innerText.trim()))throw Error('Draft exists')
  await x.click(input)
  await x.keyboard.insertText(w.text)
  await x.waitForSelector('[data-testid=tweetButtonInline]:not([disabled])')
  // Allow recent skips and edits time to propagate before the final check.
  await new Promise(resolve=>setTimeout(resolve,3500))
  const latest=await read('review')
  if(latest.since!==q.since||latest.mode!==q.mode||latest.rev!==q.rev||
     !select(db,latest,feed.rows,Date.now()).some(a=>a.id===w.id&&a.u===w.u&&a.text===w.text&&a.at===w.at))return
  if((await checkTarget(x,w))!=='ready'||!await x.evaluate(t=>document.querySelector('[data-testid=tweetTextarea_0]').innerText.trim()===t,w.text))throw Error('Target changed')
  if(Date.now()-(db.last||0)<15000)return
  // Reserve durably before the irreversible click. A lost response must never trigger a retry.
  record(w,'uncertain',true)
  await x.click('[data-testid=tweetButtonInline]')
  await x.waitForFunction(({account,text})=>[...document.querySelectorAll('article[data-testid=tweet]')].some(a=>
    a.querySelector('time')?.closest('a')?.pathname.toLowerCase().startsWith('/'+account.toLowerCase()+'/status/')&&
    a.querySelector('[data-testid=tweetText]')?.innerText.trim()===text),{account:config.account,text:w.text},{timeout:10000})
  record(w,'sent',true)
 }catch(e){db.issue=true;db.pausedAt=q.since;db.dirty=true;save()}
 finally{await x.close();if(db.dirty)await receipt()}
 if(!db.issue&&list.length>1)console.log('SHIJU_MORE')
}
await run()
console.log('SHIJU_DONE')
