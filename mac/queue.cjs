'use strict'
const HOUR = 3600000
const valid = (r, now) => Array.isArray(r) && typeof r[0] === 'string' &&
  /^\d{10,20}$/.test(r[0]) && typeof r[1] === 'string' && /^\w{1,15}$/.test(r[1]) &&
  typeof r[3] === 'string' && ['friends','creators'].includes(r[5]?.lane) &&
  Number.isSafeInteger(r[5].at) && r[5].at <= now && now - r[5].at < 24*HOUR

// Only the Mac assigns first-seen times. A mode change invalidates outstanding timers.
function select(db, q, rows, now) {
  if (!['approved','auto'].includes(q.mode) || !Number.isSafeInteger(q.since) ||
      q.since > now || !q.items || !Array.isArray(rows)) return []
  const baseline = db.since !== q.since
  if (baseline) { db.since = q.since; db.seen = {} }
  const found = new Set(), work = []
  for (const r of rows) {
    if (!valid(r,now)) continue
    const [id,u,,draft,,meta] = r
    if (found.has(id) || db.items[id]) continue
    found.add(id)
    if (!(id in db.seen)) db.seen[id] = baseline ? -1 : now
    const a = q.items[id]
    const explicit = a?.op === 'approve' && a.u === u && Number.isSafeInteger(a.at) &&
        a.at >= q.since && a.at <= now && now-a.at >= 8000
    const timed = !a && q.mode === 'auto' && db.seen[id] > 0 && now-db.seen[id] >= HOUR
    if (!explicit && !timed) continue
    const text = explicit ? a.text : draft
    if (typeof text !== 'string' || !text.trim() || text.length>5000) continue
    work.push({id,u,text:text.trim(),lane:meta.lane,explicit,at:explicit?a.at:db.seen[id]})
  }
  for(const id of Object.keys(db.seen)) if(!found.has(id)) delete db.seen[id]
  const recent = Object.values(db.items).filter(x=>x.at>now-HOUR && x.attempted)
  if(recent.length >= 30 || now-(db.last||0)<15000) return []
  return work.filter(w=>recent.filter(x=>x.lane===w.lane).length<15)
    .sort((a,b)=>Number(b.explicit)-Number(a.explicit)||a.at-b.at)
}
module.exports={select}
