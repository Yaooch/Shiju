'use strict'
const assert=require('node:assert/strict')
const fs=require('node:fs'),os=require('node:os'),path=require('node:path')
const {rest,stamp,decide,settled,metadata,check}=require('../windows/check.cjs')
const cfg={folder:'folder',feed:'feed',review:'review'}
const db={items:{}}
const now=Date.now()
const files=[{id:'feed',name:'01-评论.txt'},{id:'review',name:'04-评论审核.txt',modified:now,bytes:42}]
const key=stamp(files,cfg,db)
assert.ok(key)
const prev={key,full:now,checked:now,off:true}
assert.equal(decide(prev,key,now+10000),'off')
assert.equal(decide({...prev,off:false},key,now+10000),'idle')
assert.equal(decide(prev,key,now+1800000),'full')
assert.equal(decide({...prev,off:false},key,now+600000),'full')
assert.equal(decide({...prev,verify:true},key,now),'full')
assert.equal(decide(prev,key,now-100),'full')
assert.equal(decide(prev,null,now),'full')
assert.equal(decide(prev,stamp([files[0],{...files[1],modified:now+1}],cfg,db),now),'full')
const pair=[{name:'04-手机审核.txt',id:'q'},{name:'05-手机回执.txt',id:'r'}]
assert.equal(stamp([...files,pair[0]],cfg,db),null)
assert.equal(stamp([...files,...pair,pair[0]],cfg,db),null)
assert.notEqual(stamp([...files,...pair],cfg,db),key)
assert.equal(stamp(files,cfg,{mobile:{review:'q',receipts:'r'}}),null)
const q={since:now-15000,items:{a:{op:'approve',tap:true,at:now-3000}}}
assert.equal(settled(q,db,now),false)
assert.equal(settled(q,{items:{a:{state:'uncertain'}}},now),true)
assert.equal(settled({items:{}},{...db,dirty:true},now),false)
async function main(){
 const home=fs.mkdtempSync(path.join(os.tmpdir(),'shiju-'))
 try{
  const page={goto:async()=>{},evaluate:async()=>files}
  let gate=await check(home,page,cfg,db)
  gate.remember(q,false)
  assert.equal(fs.existsSync(home+'/idle.json'),false)
  gate=await check(home,page,cfg,db)
  gate.remember({items:{}},true)
  assert.ok(rest(home,Date.now()))
  assert.ok(!rest(home,now+160000))
  assert.equal((await check(home,page,cfg,db)).skip,true)
  fs.writeFileSync(home+'/state.json','{"dirty":true}')
  assert.equal(rest(home,Date.now()),false)
  files[1].modified++
  gate=await check(home,page,cfg,db)
  assert.ok(!gate.skip)
  gate.remember({},true)
  assert.equal(rest(home,Date.now()),false)
  assert.ok(!(await check(home,page,cfg,db)).skip)
  assert.equal(await check(home,{goto:async()=>{throw Error('timeout')}},cfg,db),null)
  global.location={origin:'https://drive.google.com',pathname:'/robots.txt'}
  global.fetch=async()=>({ok:true,text:async()=>files.map(f=>'<tr data-id="'+f.id+'"></tr>["'+f.id+'",["folder"],"'+f.name+'","text/plain",0,null,0,0,1,'+[now,now,now,now,42].join(',')+',[').join('')})
  assert.ok(stamp(await metadata(cfg),cfg,db))
  global.fetch=async()=>({ok:true,text:async()=>'<html>layout changed</html>'})
  assert.equal(stamp(await metadata(cfg),cfg,db),null)
  console.log('PASS: cache, timer, malformed responses, new phone files, pending taps, dirty receipts and lag')
 }finally{fs.rmSync(home,{recursive:true,force:true})}
}
main().catch(e=>{console.error(e);process.exitCode=1})
