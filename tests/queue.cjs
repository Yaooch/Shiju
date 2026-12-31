const assert = require('node:assert/strict')
const {select} = require('../mac/queue.cjs')
const now = Date.now(), hour=3600000
const rows=Array.from({length:40},(_,i)=>[String(10000000000+i),'user'+i,'','text'+i,'',{at:now-1,lane:i%2?'friends':'creators'}])
const q={mode:'auto',since:now-60000,items:{}}, db={items:{}}
const pick=(t,r=rows)=>select(db,q,r,now+t)
assert.equal(pick(0,rows.slice(0,1)).length,0)
assert.equal(pick(1).length,0)
assert.equal(pick(hour).length,0)
assert.equal(pick(hour+1).length,39)
q.items[rows[1][0]]={op:'skip'}
q.items[rows[2][0]]={op:'manual'}
q.items[rows[3][0]]={op:'hold'}
assert.equal(pick(hour+1).length,36)
q.items[rows[0][0]]={op:'approve',u:'user0',text:'edited',at:now}
assert.equal(pick(7999).length,0)
assert.equal(pick(8000)[0].text,'edited')
db.items[rows[0][0]]={state:'uncertain'}
assert.equal(pick(9000).length,0)
db.last=now+hour
assert.equal(pick(hour+14999).length,0)
assert.equal(pick(hour+15000,rows.concat(rows)).length,36)
for(let i=0;i<30;i++){
 db.items['test'+i]={at:now+hour,lane:i<15?'friends':'creators',attempted:true}
 if(i===14)assert.deepEqual([...new Set(pick(hour+15001).map(x=>x.lane))],['creators'])
}
assert.equal(pick(hour+20000).length,0)
assert.equal(pick(2*hour+1).length,36)
q.mode='off';assert.equal(pick(2*hour+1).length,0)
q.mode='auto';q.since=now+2*hour;assert.equal(pick(2*hour+2).length,0)
assert.equal(pick(4*hour).length,0)
console.log('PASS: initial exclusion, hour, edits, undo window, skip, manual, hold, duplicates, interval, quotas, restart and mode change')
