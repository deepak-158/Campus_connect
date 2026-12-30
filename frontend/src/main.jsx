import { ask, confirmBox } from './dialog'
import { Availability } from './delivery'
import Sessions from './sessions'
import { Blocked } from './safety'
import Admin from './admin'
import Reviews from './reviews'
import { useEffect, useRef, useState } from 'react'
import { createRoot } from 'react-dom/client'
import './tokens.css'
import './style.css'
import './theme.css'
import { live, resources, affected } from './live'
import Prefs from './prefs'
import { api, auth, setAuth, values } from './api'
import { Field, Empty, Skeleton } from './ui'
import { Brand, Icon } from './icons'
import { Avatar, Details, Onboarding } from './profile'
import Dashboard from './Dashboard'
import Auth from './Auth'
import { Pay, Chat, Profile } from './panels'
import { OrderList, OrderPage, ItemView, toOrders } from './orders'

const route = () => location.hash.slice(2).split('/') // #/orders/e12

function App() {
  const [user, setUser] = useState(null), [tab, setTab] = useState(route()[0] || 'home')
  const [paying, setPaying] = useState(null)
  const [peer, setPeer] = useState(null), [item, setItem] = useState(null), [data, setData] = useState({ msgs: [], notes: [], errands: [], sales: [], rated: [], rating: { count: 0 } })
  const [pendingPhotos, setPendingPhotos] = useState(null)
  const [ready, setReady] = useState(false)
  const [order, setOrder] = useState(route()[1] || null), [query, setQuery] = useState('')
  const [sort, setSort] = useState('new'), [toast, setToast] = useState(''), [busy, setBusy] = useState(false)
  useEffect(() => { if (!toast) return; const t = setTimeout(() => setToast(''), 3000); return () => clearTimeout(t) }, [toast])
  const [f, setF] = useState({ cat: '', cond: '', max: '', page: 0 })
  const [compose, setCompose] = useState(false)
  const [deferred, setDeferred] = useState(() => !!auth && sessionStorage.getItem('finishLater') === 'yes')
  const [list, setList] = useState([]), [more, setMore] = useState(false), [edit, setEdit] = useState(null), [error, setError] = useState('')
  useEffect(() => {
    const back = () => { const [t, o] = route(); setTab(t || 'home'); setOrder(o || null) }
    addEventListener('popstate', back); return () => removeEventListener('popstate', back)
  }, [])
  useEffect(() => {
    const hash = `#/${tab}${order ? '/' + order : ''}`
    if (location.hash !== hash) history.pushState(null, '', hash)
  }, [tab, order])
  const signOut = () => { api('/auth/logout', 'POST', { refresh: sessionStorage.getItem('refresh') }).catch(() => {}); setPaying(null); setAuth(''); setUser(null); setPeer(null); setItem(null); setTab('home') }
  const [size, setSize] = useState(100)
  const requests = useRef({})
  const load = async (events = ['refresh']) => {
    if (!user || !auth) return
    const scope = requests.current
    const paths = {
      me: '/me', msgs: '/messages?limit=' + size, notes: '/notes', errands: '/errands',
      sales: '/sales', rated: '/ratings/mine', rating: '/users/' + user.id + '/rating'
    }
    await Promise.all(resources(new Set(events), tab, user).map(async key => {
      const seq = scope[key] = (scope[key] || 0) + 1
      if (key === 'list') {
        const params = new URLSearchParams({ q: query, sort, page: f.page, ...(tab !== 'errands' && { cat: f.cat, cond: f.cond, mine: tab === 'sell', saved: !!f.saved && tab === 'items', ...(f.max && { max: f.max }) }) })
        paths.list = (tab === 'errands' ? '/errands/board?' : '/items?') + params
      }
      const result = await api(paths[key])
      if (!auth || scope !== requests.current || scope[key] !== seq) return
      if (key === 'list') {
        setList(result.rows); setMore(result.more)
        if (!result.rows.length && f.page) setF({ ...f, page: f.page - 1 })
      } else if (key === 'me') {
        setUser(current => current === user && result.id === user.id ? result : current)
      } else {
        setData(previous => ({ ...previous, [key]: result }))
        if (key === 'msgs' && result.some(m => m.recipient.id === user.id && !m.deliveredAt))
          api('/messages/delivered', 'POST').catch(() => {})
      }
    }))
  }
  useEffect(() => { if (auth) api('/me').then(setUser).catch(() => setAuth('')) }, [])
  const latest = useRef(load); latest.current = load
  useEffect(() => {
    if (!user) return
    const t = setTimeout(() => latest.current(['list']).catch(x => setError(x.message)), 300)
    return () => clearTimeout(t)
  }, [query, sort, f])
  useEffect(() => {
    if (user && size > 100) latest.current(['msgs']).catch(x => setError(x.message))
  }, [size])
  useEffect(() => {
    if (!user) return
    let ws, timer, batch, connected = false, done = false
    const pending = new Set()
    const connect = () => {
      ws = new WebSocket(location.origin.replace(/^http/, 'ws') + '/ws')
      live.ws = ws
      ws.onopen = () => ws.send(auth.slice(7))
      ws.onmessage = e => {
        if (done) return
        if (e.data.includes(':')) return dispatchEvent(new CustomEvent('live', { detail: e.data }))
        // Login already loads the initial screen. Reconnects must catch up on missed events.
        if (e.data === 'refresh' && !connected) { connected = true; return }
        for (const field of e.data.split(',')) pending.add(field)
        batch ??= setTimeout(() => {
          const updates = [...pending]
          pending.clear(); batch = undefined
          if (updates.includes('runners')) dispatchEvent(new Event('runners'))
          latest.current(updates).catch(x => setError(x.message))
        }, 120)
      }
      ws.onclose = () => { if (!done) timer = setTimeout(() => api('/me').catch(() => {}).finally(() => { if (!done) connect() }), 3000) }
    }
    connect()
    return () => {
      done = true; clearTimeout(timer); clearTimeout(batch)
      requests.current = {}; live.ws = null; ws.close()
    }
  }, [user?.id])
  useEffect(() => {
    if (!user) return
    const deadlines = data.errands.filter(e => e.status === 'OPEN' && !e.expired && e.created)
      .map(e => Date.parse(e.created) + 86400000).filter(Number.isFinite)
    if (!deadlines.length) return
    const delay = Math.min(...deadlines) - Date.now() + 100
    const t = setTimeout(() => latest.current(['errands']).catch(x => setError(x.message)), delay < 0 ? 30000 : delay)
    return () => clearTimeout(t)
  }, [user?.id, data.errands])
  useEffect(() => { setPendingPhotos(null) }, [user?.id, tab])
  const loadedUser = useRef(null)
  useEffect(() => {
    let active = true
    setList([]); setEdit(null); setItem(null); setError(''); setReady(false)
    const first = loadedUser.current !== user?.id
    loadedUser.current = user?.id
    if (!user) {
      setData({ msgs: [], notes: [], errands: [], sales: [], rated: [], rating: { count: 0 } })
      setSize(100)
      return
    }
    const initial = ['msgs', 'notes', 'errands', 'sales', 'rated', 'rating', 'list']
    const pages = { orders: ['sales', 'errands', 'rated'], chat: ['msgs'], notes: ['notes'], profile: ['rating'], home: ['errands', 'sales'], errands: ['errands'], items: ['list'], sell: ['list'] }
    load(first ? initial : (pages[tab] || [])).catch(x => { if (active) setError(x.message) }).finally(() => { if (active) setReady(true) })
    return () => { active = false; requests.current.list = (requests.current.list || 0) + 1 }
  }, [user?.id, tab])
  const heading = useRef(), moved = useRef(false)
  useEffect(() => {
    if (!heading.current) return
    document.title = heading.current.textContent + ' · Campus Connect'
    if (moved.current) heading.current.focus()
    moved.current = true
  }, [tab, order, item?.id, ready, deferred, user?.profileComplete])
  useEffect(() => { if (user?.admin && !['admin', 'notes', 'profile'].includes(tab)) setTab('admin') }, [user?.admin, tab])
  if (!user) return <Auth onUser={next => { sessionStorage.removeItem('finishLater'); setDeferred(false); setUser(next) }} />
  const updateUser = next => setUser(current => current?.id === next.id ? next : current)
  if (!user.admin && user.profileComplete === false && !deferred) {
    return <Onboarding user={user} update={updateUser} signOut={signOut} later={() => {
      sessionStorage.setItem('finishLater', 'yes')
      setDeferred(true)
    }} />
  }
  const host = user.role === 'HOSTELLER', selling = tab === 'sell', market = tab === 'items' || selling, listing = market || tab === 'errands', form = host && listing && tab !== 'items'
  const unread = data.notes.filter(n => !n.seen).length
  const run = async (...args) => {
    const personal = /^\/(messages|notes)/.test(args[0])
    try { await api(...args) }
    catch (x) { setError(x.message); if (!personal) await load(affected(args[0])).catch(() => {}); return false }
    setError('')
    if (!personal) setToast('Saved')
    if (!personal || live.ws?.readyState !== 1) await load(affected(args[0])).catch(x => setError(x.message))
    return true
  }
  const track = key => { setOrder(key); setTab('orders') }
  async function uploadPhotos(job) {
    try {
      await api(`/items/${job.id}/gallery`, 'POST', job.files)
      setPendingPhotos(null)
      setToast('Photos saved')
    } catch (x) {
      setPendingPhotos({ ...job, error: x.message })
    }
  }
  async function submit(e) {
    const { photo, more, ...v } = values(e), target = e.target, extra = [...(target.elements.more?.files || [])]
    if (extra.length > 3 || extra.some(x => x.size > 2 * 1024 * 1024)) return setError('Choose up to 3 extra photos, each under 2 MB.')
    if (photo?.size > 2 * 1024 * 1024) return setError('The photo is over 2 MB. Choose a smaller one.')
    setBusy(true)
    try {
      const saved = await api(edit ? `/items/${edit.id}` : selling ? '/items' : '/errands', edit ? 'PUT' : 'POST', v)
      target.reset(); setCompose(false); setToast(edit ? 'Changes saved' : selling ? 'Item listed' : 'Request posted'); setEdit(null); setError('')
      if (photo?.size || extra.length) {
        const files = new FormData()
        if (photo?.size) files.append('photo', photo)
        for (const file of extra) files.append('extra', file)
        await uploadPhotos({ id: saved.id, title: saved.title, files })
      }
    } catch (x) { setError(x.message) }
    setBusy(false)
    await load([selling ? 'items' : 'errands']).catch(x => setError(x.message))
  }
  const unreadChats = data.msgs.filter(m => m.recipient.id === user.id && !m.readAt).length
  const nav = user.admin ? [['admin', 'Admin'], ['notes', 'Alerts'], ['profile', 'Profile']] : [['home', 'Home'], ['errands', host ? 'Requests' : 'Deliveries'], ...(host ? [['items', 'Market'], ['sell', 'Sell']] : []), ['orders', 'Orders'], ['chat', 'Messages'], ['notes', 'Alerts'], ['profile', 'Profile']]
  const rows = list.filter(x => market ? x.seller && (x.seller.id === user.id) === selling : x.requester) // filtered and sorted by the server
  const found = nav.some(n => n[0] === tab)
  const title = item ? 'Item' : found ? nav.find(n => n[0] === tab)[1] : 'Page not found'
  const pick = (k, label, opts) => <select aria-label={label} value={f[k]} onChange={e => setF({ ...f, [k]: e.target.value, page: 0 })}><option value="">{label}</option>{opts.map(o => <option key={o}>{o}</option>)}</select>
  const cats = ['Books', 'Electronics', 'Furniture', 'Notes', 'Accessories', 'Other'], conds = ['New', 'Like New', 'Good', 'Used']
  const go = k => { setF({ cat: '', cond: '', max: '', page: 0 }); setTab(k); setOrder(null); setItem(null); setQuery(''); setCompose(false) }
  const create = k => { go(k); setCompose(true) }
  const counts = { notes: unread, chat: unreadChats }
  const img = x => x.photo ? <img src={'/api/images/' + x.photo} alt="" loading="lazy" /> : <div className="noimg" aria-hidden="true"><Icon name="items" />{x.category || 'Item'}</div>
  return <div className="shell">
    <button className="skip" onClick={() => heading.current.focus()}>Skip to content</button>
    <aside className="rail">
      <Brand />
      <nav aria-label="Main">{nav.map(([k, t]) => <button key={k} title={t} data-k={k} aria-label={counts[k] ? t + ', ' + counts[k] + ' unread' : t} aria-current={tab === k ? 'page' : undefined} onClick={() => go(k)}>
        <Icon name={k} /><span>{t}</span>{counts[k] > 0 && <span className="badge">{counts[k]}</span>}
      </button>)}</nav>
      <div className="who">
        <button onClick={() => go('profile')} aria-label="My profile"><Avatar user={user} />
          <span><b title={user.name}>{user.name}</b><small>{user.admin ? 'Administrator' : host ? 'Hosteller' : 'Day scholar'}</small></span>
        </button>
        <button onClick={signOut} aria-label="Sign out" title="Sign out"><Icon name="exit" /></button>
      </div>
    </aside>
    <main>
      <div className="topbar">
        <Brand />
        <button aria-label={'Alerts, ' + unread + ' unread'} aria-current={tab === 'notes' ? 'page' : undefined} onClick={() => go('notes')}><Icon name="notes" />{unread > 0 && <span className="badge">{unread}</span>}</button>
        <button aria-label="Profile" aria-current={tab === 'profile' ? 'page' : undefined} onClick={() => go('profile')}><Avatar user={user} /></button>
      </div>
      <h1 ref={heading} tabIndex={-1}>{title}</h1>
    {ready && !found && <button className="primary" onClick={() => go('home')}>Go to Home</button>}
    {error && <div role="alert">{error} <button onClick={() => { setError(''); load().catch(x => setError(x.message)) }}>Retry</button></div>}
    {selling && pendingPhotos && <div role="alert">
      “{pendingPhotos.title}” was saved. The photos failed to upload. {pendingPhotos.error}
      <div className="actions"><button disabled={busy} onClick={async () => {
        setBusy(true)
        try { await uploadPhotos(pendingPhotos); await load(['items']).catch(x => setError(x.message)) }
        finally { setBusy(false) }
      }}>Retry photos</button><button disabled={busy} onClick={() => setPendingPhotos(null)}>Keep listing as is</button></div>
    </div>}
    {!user.admin && !user.emailVerified && tab !== 'profile' && <div role="status" className="notice">Verify your email to post, sell, buy or accept deliveries. <button onClick={() => go('profile')}>Verify now</button></div>}
    {toast && <p className="toast" role="status">{toast}</p>}
    {paying && <Pay target={paying} run={run} close={() => setPaying(null)} />}
    {!ready ? <Skeleton /> : <div className="view" key={tab}>
    {tab === 'home' && <Dashboard user={user} data={data} go={go} track={track} create={create} />}
    {tab === 'orders' && (order ? <OrderPage id={order} user={user} data={data} run={run} pay={setPaying} back={() => setOrder(null)} /> : <OrderList user={user} data={data} open={setOrder} />)}
    {tab === 'chat' && data.msgs.length >= size && size < 2000 && <button onClick={() => setSize(size + 100)}>Load older messages</button>}
    {tab === 'chat' && <Chat user={user} peer={peer} setPeer={setPeer} run={run} msgs={data.msgs} orders={toOrders(data, user)} track={track} />}
    {tab === 'admin' && user.admin && <Admin run={run} />}
    {tab === 'profile' && <div className="settings">
      <Details user={user} update={updateUser} />
      <div>
        <Profile user={user} run={run} />
        {!user.admin && <><Reviews user={user.id} /><Prefs /><Blocked /></>}
        <Sessions />
        <button className="mobile-exit" onClick={signOut}><Icon name="exit" />Sign out</button>
      </div>
    </div>}
    {tab === 'notes' && (data.notes.length ? <><button onClick={() => run('/notes/seen', 'POST')}>Mark all read</button>
      <ul className="rows">{data.notes.map(n => <li key={n.id} className={n.seen ? '' : 'unread'}><div>{n.text}{n.at && <p className="muted">{new Date(n.at).toLocaleString()}</p>}</div>{!n.seen && <button onClick={() => run(`/notes/${n.id}/seen`, 'POST')}>Mark read</button>}</li>)}</ul></> : <Empty title="All quiet" hint="Updates on your orders and messages appear here." />)}
    {item && (rows.some(x => x.id === item.id)
      ? <ItemView key={item.id} item={rows.find(x => x.id === item.id)} user={user} data={data} run={run} track={track} back={() => setItem(null)} />
      : <p role="status">This item is no longer available. <button onClick={() => setItem(null)}>Back to market</button></p>)}
    {tab === 'errands' && <Availability host={host} />}
    {listing && !item && <div className={form ? 'split' : ''}>
    <section><div className="toolbar"><input type="search" aria-label="Search" placeholder={market ? 'Search items' : 'Search by item or drop point'} value={query} onChange={e => { setQuery(e.target.value); setF({ ...f, page: 0 }) }} />
      <select aria-label="Sort" value={sort} onChange={e => { setSort(e.target.value); setF({ ...f, page: 0 }) }}><option value="new">Newest</option><option value="relevant">Most relevant</option><option value="low">Lowest price</option><option value="high">Highest price</option></select>
      {market && <>{!selling && <button aria-pressed={!!f.saved} onClick={() => setF({ ...f, saved: !f.saved, page: 0 })}>{f.saved ? 'Showing saved' : 'Saved only'}</button>}{pick('cat', 'All categories', cats)}{pick('cond', 'Any condition', conds)}<input type="number" min="0" aria-label="Maximum price" placeholder="Max ₹" value={f.max} onChange={e => setF({ ...f, max: e.target.value, page: 0 })} /></>}</div>{!rows.length ? <Empty title={query ? 'No matches' : selling ? 'You have nothing listed' : market ? 'Nothing for sale yet' : 'No requests'} hint={query ? 'Try a different search.' : form ? 'Add one with the form.' : 'Check back soon.'} /> :
      <ul className={market ? 'grid' : 'rows'}>{rows.map(x => <li key={x.id}>
        {market && img(x)}
        <div><h2 title={x.title || x.details}>{x.title || x.details}</h2>
          <p className="muted">{market ? [selling ? x.description : x.seller.name, x.category, x.condition].filter(Boolean).join(' · ') : `${x.dropPoint} · ${host ? (x.runner?.name || 'no runner yet') : x.requester.name}`}</p></div>
        {!market && <em className="tag" data-s={x.expired ? 'expired' : x.status.toLowerCase()}>{x.expired ? 'expired' : x.status.toLowerCase()}</em>}
        {market && x.reserved && <em className="tag">Reserved</em>}
        <strong className="price">₹{x.price ?? x.reward}</strong>
        <span className="actions">
          {market ? !selling ? <button onClick={() => setItem(x)}>View</button> : <>
            {x.seller.id === user.id && !x.reserved && <button onClick={() => setEdit(x)}>Edit</button>}
            {x.seller.id === user.id && <button onClick={async () => await confirmBox(x.reserved ? 'A buyer has reserved this. Remove it and cancel their request?' : 'Remove this listing?') && run(`/items/${x.id}`, 'DELETE')}>Remove</button>}</>
          : host || x.runner ? <button onClick={() => track('e' + x.id)}>Track</button>
          : <button className="primary" onClick={async () => { const t = await ask('Estimated delivery time in minutes (5 to 240)', '30'); if (t !== null && await run(`/errands/${x.id}/accept?eta=${parseInt(t, 10)}`, 'POST') === true) track('e' + x.id) }}>Accept</button>}
        </span></li>)}</ul>}
      {(f.page > 0 || more) && <div className="actions"><button disabled={!f.page} onClick={() => setF({ ...f, page: f.page - 1 })}>Previous</button><span>Page {f.page + 1}</span><button disabled={!more} onClick={() => setF({ ...f, page: f.page + 1 })}>Next</button></div>}</section>
    {form && !edit && <button type="button" className="compose-toggle primary" aria-expanded={compose} onClick={() => setCompose(!compose)}>{compose ? 'Close form' : market ? 'Sell something' : 'New request'}</button>}
    {form && <form className={compose || edit ? 'composer show' : 'composer'} key={tab + edit?.id} onSubmit={submit}>
      <h2>{edit ? 'Edit item' : market ? 'Sell something' : 'New request'}</h2>
      {market ? <>
        <Field label="Item" name="title" maxLength={200} defaultValue={edit?.title} autoFocus={!!edit} />
        <Field label="Description" name="description" maxLength={1000} required={false} defaultValue={edit?.description} />
        <Field label="Price (₹)" name="price" type="number" min="0" defaultValue={edit?.price} />
        <label>Category<select name="category" defaultValue={edit?.category || 'Other'}>{cats.map(o => <option key={o}>{o}</option>)}</select></label>
        <label>Condition<select name="condition" defaultValue={edit?.condition || 'Good'}>{conds.map(o => <option key={o}>{o}</option>)}</select></label>
        <Field label="Photo (max 2 MB)" name="photo" type="file" accept="image/png,image/jpeg" required={false} />
        <Field label="More photos (up to 3, replaces earlier ones)" name="more" type="file" multiple accept="image/png,image/jpeg" required={false} />
      </> : <>
        <Field label="What do you need?" name="details" maxLength={200} />
        <Field label="Buy or collect from (optional)" name="pickup" maxLength={200} required={false} />
        <Field label="Drop point" name="dropPoint" maxLength={100} />
        <Field label="Reward (₹)" name="reward" type="number" min="0" />
      </>}
      <button className="primary" disabled={busy || (selling && !!pendingPhotos)}>{busy ? 'Saving…' : edit ? 'Save changes' : market ? 'List item' : 'Post request'}</button>
      {edit && <button type="button" onClick={() => setEdit(null)}>Cancel editing</button>}
    </form>}
    </div>}
    </div>}
    </main>
  </div>
}
createRoot(document.getElementById('root')).render(<App />)
