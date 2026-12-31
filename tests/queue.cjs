const assert = require('node:assert/strict')
const {select} = require('../mac/queue.cjs')
const now = Date.now(), hour=3600000
const rows=Array.from({length:40},(_,i)=>[String(10000000000+i),'user'+i,'','text'+i,'',{at:now-1,lane:i%2?'friends':'creators'}])
const q={mode:'approved',policy:'tap-v1',since:now-60000,items:{}}, db={items:{}}
const pick=(t,r=rows)=>select(db,q,r,now+t)
const [id,u]=rows[0], tap={op:'approve',tap:true,u,text:'edited',at:now}
db.seen={[id]:now-2*hour}
for (const t of [0,hour,hour+1,23*hour])assert.deepEqual(pick(t),[])
q.items[id]=tap
for(const mode of ['off','auto','unknown',null])assert.deepEqual(select(db,{...q,mode},rows,now+hour),[])
assert.deepEqual(select(db,{...q,policy:null},rows,now+hour),[])
for(const change of [{tap:undefined},{tap:'true'},{op:'hold'},{op:'skip'},{op:'manual'},{u:'wrong'},{text:' '},{at:q.since-1}]){
 q.items[id]={...tap,...change}
 assert.deepEqual(pick(hour+1),[])
}
q.items[id]=tap
assert.deepEqual(pick(7999),[])
assert.equal(pick(8000)[0].text,'edited')
assert.equal(pick(8000,rows.concat(rows)).length,1)
db.items[id]={state:'uncertain'}
assert.deepEqual(pick(hour),[])
delete db.items[id]
db.last=now+hour
assert.equal(pick(hour+14999).length,0)
assert.equal(pick(hour+15000).length,1)
for(let i=0;i<15;i++)db.items['test'+i]={at:now+hour,lane:'creators',attempted:true}
assert.deepEqual(pick(hour+15001),[])
assert.equal(pick(2*hour+1).length,1)
assert.deepEqual(pick(24*hour),[])
console.log('PASS: only new explicit taps, legacy rejection, no timed replies, cancellation, text, deduplication, rate limits')
