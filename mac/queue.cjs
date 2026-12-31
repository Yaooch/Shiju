'use strict'
const HOUR = 3600000
const valid = (r, now) => Array.isArray(r) && typeof r[0] === 'string' &&
  /^\d{10,20}$/.test(r[0]) && typeof r[1] === 'string' && /^\w{1,15}$/.test(r[1]) &&
  typeof r[3] === 'string' && ['friends','creators'].includes(r[5]?.lane) &&
  Number.isSafeInteger(r[5].at) && r[5].at <= now && now - r[5].at < 24*HOUR

// Older modes and approvals lack the explicit phone tap contract.
function enabled(q){
  return q?.mode==='approved' && q.policy==='tap-v1'
}
function select(db, q, rows, now) {
  if (!enabled(q) || !Number.isSafeInteger(q.since) ||
      q.since > now || !q.items || !Array.isArray(rows)) return []
  const found = new Set(), work = []
  for (const r of rows) {
    if (!valid(r,now)) continue
    const [id,u,,,,meta] = r
    if (found.has(id) || db.items[id]) continue
    found.add(id)
    const a = q.items[id]
    const explicit = a?.op === 'approve' && a.tap===true && a.u === u && Number.isSafeInteger(a.at) &&
        a.at >= q.since && a.at <= now && now-a.at >= 8000
    if (!explicit) continue
    const text = a.text
    if (typeof text !== 'string' || !text.trim() || text.length>5000) continue
    work.push({id,u,text:text.trim(),lane:meta.lane,at:a.at})
  }
  const recent = Object.values(db.items).filter(x=>x.at>now-HOUR && x.attempted)
  if(recent.length >= 30 || now-(db.last||0)<15000) return []
  return work.filter(w=>recent.filter(x=>x.lane===w.lane).length<15)
    .sort((a,b)=>a.at-b.at)
}
module.exports={select,enabled}
