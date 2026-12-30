import { ask } from './dialog'
import { useEffect, useState } from 'react'
import { api } from './api'
import { Empty, Skeleton } from './ui'

export default function Admin({ run }) {
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)
  const [view, setView] = useState('users'), [q, setQ] = useState(''), [page, setPage] = useState(0), [list, setList] = useState([]), [stats, setStats] = useState({}), [tick, setTick] = useState(0)
  useEffect(() => { api('/admin/stats').then(setStats).catch(() => {}) }, [tick])
  useEffect(() => {
    let stale = false
    setList([]); setError(''); setLoading(true)
    api(`/admin/${view}?page=${page}&q=${encodeURIComponent(q)}`).then(r => {
      if (!stale) setList(r)
    })
      .catch(x => { if (!stale) setError(x.message) })
      .finally(() => { if (!stale) setLoading(false) })
    return () => { stale = true }
  }, [view, q, page, tick])
  const act = async path => {
    const reason = (await ask('Reason (saved in the audit log)'))?.trim()
    if (reason) { await run(path, 'POST', { reason: reason.slice(0, 200) }); setTick(t => t + 1) }
  }
  const text = x => view === 'users' ? <><b>{x.name}</b> {x.suspended && <em className="tag" data-s="expired">Suspended</em>}<p className="muted">{x.email}</p></>
    : view === 'items' ? `${x.title} · ₹${x.price} · ${x.seller.name}`
    : view === 'reports' ? `${x.target} · ${x.reason} · by ${x.reporter.name}`
    : view === 'deliveries' ? `#${x.id} · ${x.details} · ${x.expired ? 'expired' : x.status.toLowerCase()} · ${x.requester.name} → ${x.runner?.name || 'no runner'}`
    : view === 'reviews' ? `#${x.id} · ${x.stars}★ · ${x.from} on ${x.to} · ${x.comment || '(no comment)'}`
    : view === 'disputes' ? `Payment #${x.id} · ₹${x.amount} · ${x.payer.name} to ${x.payee.name} · ${x.dispute}${x.resolution ? ` · resolved: ${x.resolution}` : ''}`
    : `${new Date(x.at).toLocaleString()} · ${x.admin} · ${x.action} · ${x.reason}`
  return <>
    <ul className="stats">{['users', 'suspended', 'listings', 'reservations', 'deliveries', 'payments'].filter(k => k in stats).map(k => <li key={k}><strong>{stats[k]}</strong><span>{k[0].toUpperCase() + k.slice(1)}</span></li>)}</ul>
    <div className="toolbar">
      <select aria-label="Section" value={view} onChange={e => { setView(e.target.value); setPage(0); setQ(''); setList([]) }}><option value="users">Users</option><option value="items">Listings</option><option value="reports">Reports</option><option value="disputes">Payment disputes</option><option value="deliveries">Deliveries</option><option value="reviews">Reviews</option><option value="audit">Audit log</option></select>
      {(view === 'users' || view === 'items') && <input type="search" aria-label="Search" placeholder={view === 'users' ? 'Search by name or email' : 'Search listings'} value={q} onChange={e => { setQ(e.target.value); setPage(0) }} />}
    </div>
    {error ? <p role="alert">{error} <button onClick={() => setTick(t => t + 1)}>Retry</button></p> :
      loading ? <Skeleton /> : !list.length ? <Empty title={q ? 'No matches' : 'Nothing to show'} hint={page ? 'Go back to the previous page.' : q ? 'Try a different search.' : ''} /> : <ul className="rows">{list.map(x => <li key={view + x.id}><div>{text(x)}</div>
      {view === 'users' && <button onClick={() => act(`/admin/users/${x.id}/${x.suspended ? 'reactivate' : 'suspend'}`)}>{x.suspended ? 'Reactivate' : 'Suspend'}</button>}
      {view === 'items' && <button onClick={() => act(`/admin/items/${x.id}/remove`)}>Remove</button>}
      {view === 'reviews' && x.comment && <button onClick={() => act(`/admin/reviews/${x.id}/remove`)}>Remove comment</button>}
      {view === 'disputes' && !x.resolution && <button onClick={() => act(`/admin/disputes/${x.id}/resolve`)}>Resolve</button>}</li>)}</ul>}
    {view !== 'disputes' && (page || list.length === 20) ? <div className="actions">
      <button disabled={!page || loading} onClick={() => setPage(page - 1)}>Previous</button>
      <span>Page {page + 1}</span>
      <button disabled={loading || list.length < 20} onClick={() => setPage(page + 1)}>Next</button>
    </div> : null}
  </>
}
