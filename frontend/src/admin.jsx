import { ask } from './dialog'
import { useEffect, useState } from 'react'
import { api } from './api'

export default function Admin({ run }) {
  const [error, setError] = useState('')
  const [view, setView] = useState('users'), [q, setQ] = useState(''), [page, setPage] = useState(0), [list, setList] = useState([]), [stats, setStats] = useState({}), [tick, setTick] = useState(0)
  useEffect(() => { api('/admin/stats').then(setStats).catch(() => {}) }, [tick])
  useEffect(() => {
    let stale = false
    setList([]); setError('')
    api(`/admin/${view}?page=${page}&q=${encodeURIComponent(q)}`).then(r => { if (!stale) setList(r) })
      .catch(x => { if (!stale) setError(x.message) })
    return () => { stale = true }
  }, [view, q, page, tick])
  const act = async path => {
    const reason = (await ask('Reason (saved in the audit log)'))?.trim()
    if (reason) { await run(path, 'POST', { reason: reason.slice(0, 200) }); setTick(t => t + 1) }
  }
  const text = x => view === 'users' ? `${x.name} · ${x.email}${x.suspended ? ' · suspended' : ''}`
    : view === 'items' ? `${x.title} · ₹${x.price} · ${x.seller.name}`
    : view === 'reports' ? `${x.target} · ${x.reason} · by ${x.reporter.name}`
    : view === 'deliveries' ? `#${x.id} · ${x.details} · ${x.expired ? 'expired' : x.status.toLowerCase()} · ${x.requester.name} → ${x.runner?.name || 'no runner'}`
    : view === 'reviews' ? `#${x.id} · ${x.stars}★ · ${x.from} on ${x.to} · ${x.comment || '(no comment)'}`
    : view === 'disputes' ? `Payment #${x.id} · ₹${x.amount} · ${x.payer.name} to ${x.payee.name} · ${x.dispute}${x.resolution ? ` · resolved: ${x.resolution}` : ''}`
    : `${new Date(x.at).toLocaleString()} · ${x.admin} · ${x.action} · ${x.reason}`
  return <>
    <ul className="stats">{Object.entries(stats).map(([k, v]) => <li key={k}><strong>{v}</strong><span>{k}</span></li>)}</ul>
    <div className="toolbar">
      <select aria-label="Section" value={view} onChange={e => { setView(e.target.value); setPage(0); setQ(''); setList([]) }}><option value="users">Users</option><option value="items">Listings</option><option value="reports">Reports</option><option value="disputes">Payment disputes</option><option value="deliveries">Deliveries</option><option value="reviews">Reviews</option><option value="audit">Audit log</option></select>
      {(view === 'users' || view === 'items') && <input type="search" aria-label="Search" placeholder="Search" value={q} onChange={e => { setQ(e.target.value); setPage(0) }} />}
    </div>
    {error ? <p role="alert">{error} <button onClick={() => setTick(t => t + 1)}>Retry</button></p> :
      !list.length ? <p>Nothing to show.</p> : <ul className="rows">{list.map(x => <li key={view + x.id}><div>{text(x)}</div>
      {view === 'users' && <button onClick={() => act(`/admin/users/${x.id}/${x.suspended ? 'reactivate' : 'suspend'}`)}>{x.suspended ? 'Reactivate' : 'Suspend'}</button>}
      {view === 'items' && <button onClick={() => act(`/admin/items/${x.id}/remove`)}>Remove</button>}
      {view === 'reviews' && x.comment && <button onClick={() => act(`/admin/reviews/${x.id}/remove`)}>Remove comment</button>}
      {view === 'disputes' && !x.resolution && <button onClick={() => act(`/admin/disputes/${x.id}/resolve`)}>Resolve</button>}</li>)}</ul>}
    {view !== 'disputes' && <div className="actions"><button disabled={!page} onClick={() => setPage(page - 1)}>Previous</button><button disabled={list.length < 20} onClick={() => setPage(page + 1)}>Next</button></div>}
  </>
}
