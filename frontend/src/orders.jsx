import { ask, confirmBox } from './dialog'
import Payments from './payments'
import Reviews from './reviews'
import { History } from './delivery'
import ItemExtras from './extras'
import { report } from './safety'
import { useEffect, useState } from 'react'
import { api } from './api'
import { Stars, Empty, Bubbles, Composer } from './ui'
import { Avatar } from './profile'

// One shape for both kinds. payer pays, payee receives.
export function toOrders({ sales, errands }, me) {
  return [
    ...errands.filter(e => e.requester.id === me.id || e.runner?.id === me.id).map(e => {
      const steps = ['Posted', 'Accepted', ...(e.pickup ? ['Picked up'] : []), 'Out for delivery', 'Delivered']
      const done = e.status === 'DELIVERED' ? steps.length : e.outForDelivery ? steps.length - 1 : e.pickedUp ? 3 : e.status === 'ACCEPTED' ? 2 : 1
      return progress({ key: 'e' + e.id, path: `/errands/${e.id}`, raw: e, errand: true, title: e.details, amount: e.reward, payer: e.requester, payee: e.runner, steps, done, expired: e.expired })
    }),
    ...sales.map(s => progress({
      key: 's' + s.id, path: `/sales/${s.id}`, raw: s, title: s.reservedTitle ?? s.item.title, amount: s.reservedPrice ?? s.item.price, payer: s.buyer, payee: s.item.seller,
      steps: ['Reserved', 'Seller accepted'], declined: s.status === 'DECLINED', done: s.status === 'SOLD' ? 2 : 1 }))]
}
function progress(o) {
  o.free = Number(o.amount) === 0
  if (!o.free) {
    o.steps.push('Payment submitted', o.raw.refunded ? 'Refunded' : 'Confirmed by recipient')
    if (o.raw.received || o.raw.refunded) o.done = o.steps.length
    else if (o.raw.paymentRef) o.done = o.steps.length - 1
  }
  o.closed = !!(o.expired || o.declined || o.done === o.steps.length)
  return o
}
const label = o => o.expired ? 'Expired' : o.declined ? 'Cancelled' : o.steps[o.done - 1]

function nextStep(o, me) {
  const r = o.raw, paying = o.payer.id === me
  if (o.closed) return null
  if (!paying && o.errand && r.status === 'ACCEPTED') return r.outForDelivery ? 'Mark delivered' : r.pickup && !r.pickedUp ? 'Mark picked up' : 'Start delivery'
  if (!paying && r.status === 'REQUESTED') return 'Accept or decline the buyer'
  if (paying && !r.paymentRef && r.status === (o.errand ? 'DELIVERED' : 'SOLD')) return 'Pay now'
  if (!paying && r.paymentRef && !r.received) return 'Confirm payment'
}

export function Todo({ user, data, open }) {
  const todo = toOrders(data, user).filter(o => nextStep(o, user.id))
  if (!todo.length) return null
  return <section aria-label="Needs your action"><h2>Needs your action</h2><ul className="rows">{todo.map(o => <li key={o.key}>
    <div><h2>{o.title}</h2><p className="muted">{nextStep(o, user.id)}</p></div><button className="primary" onClick={() => open(o.key)}>Open</button></li>)}</ul></section>
}

export function OrderList({ user, data, open }) {
  const [past, setPast] = useState(false)
  const all = toOrders(data, user)
  const shown = all.filter(o => past === o.closed)
  if (!all.length) return <Empty title="No orders yet" hint="Deliveries and purchases you take part in appear here." />
  return <><div className="segment">{[false, true].map(v => <button key={String(v)} aria-pressed={past === v} onClick={() => setPast(v)}>{v ? 'History' : 'Active'}</button>)}</div>
  {!shown.length && <p className="muted">Nothing here yet.</p>}<ul className="rows">{shown.map(o => <li key={o.key}>
    <div><h2>{o.title}</h2><p className="muted">{o.errand ? 'Delivery' : 'Purchase'}</p></div>
    <em className="tag">{label(o)}</em><strong className="price">₹{o.amount}</strong><button onClick={() => open(o.key)}>Track</button></li>)}</ul></>
}

export function OrderPage({ id, user, data, run, pay, back }) {
  const o = toOrders(data, user).find(x => x.key === id)
  const paying = o && o.payer.id === user.id
  const other = o && (paying ? o.payee : o.payer)
  const [rating, setRating] = useState(null)
  useEffect(() => { setRating(null); if (other) api(`/users/${other.id}/rating`).then(setRating).catch(() => {}) }, [other?.id])
  if (!o) return <><button className="link" onClick={back}>← All orders</button><Empty title="Not available" hint="This order was withdrawn or is no longer yours." /></>
  const r = o.raw, post = a => () => run(`${o.path}/${a}`, 'POST')
  const thread = data.msgs.filter(m => (m.thread === o.key || (!o.errand && !m.thread)) && other && [m.sender.id, m.recipient.id].includes(other.id))
  const complete = o.errand ? r.status === 'DELIVERED' : r.status === 'SOLD'
  return <article className="order">
    <div className="order-main">
    <button className="link" onClick={back}>← All orders</button>
    <header><h2>{o.title}</h2><strong className="price">₹{o.amount}</strong></header>
    <p className="muted">{o.errand && `${r.pickup ? `From ${r.pickup}. ` : ''}Drop at ${r.dropPoint}. `}{other ? `With ${other.name}${rating?.count ? `, rated ${rating.average.toFixed(1)}` : ''}` : !o.expired && 'Waiting for a day scholar to accept.'}</p>
    {o.expired ? <p role="status">This request expired after 24 hours. You can withdraw it and post a new one.</p> :
      o.declined ? <p role="status">This reservation was cancelled.</p> :
      <ol className="steps">{o.steps.map((s, i) => <li key={s} className={i < o.done ? 'done' : ''} aria-current={i === o.done - 1 ? 'step' : undefined}>{s}</li>)}</ol>}
    {o.errand && <History id={r.id} version={r} />}
    {o.free ? <p>No payment due</p> : <Payments key={o.key} order={o.key} version={r} me={user.id} run={run} />}
    <div className="actions">
      {o.errand ? <>
        {r.runner && <button className="link" onClick={() => report('errand', r.id)}>Report a problem</button>}
        {!paying && r.status === 'ACCEPTED' && !r.outForDelivery && <>
          {r.pickup && !r.pickedUp ? <button className="primary" onClick={post('pickup')}>Mark picked up</button> : <button className="primary" onClick={post('out')}>Out for delivery</button>}
          {!r.pickedUp && <button onClick={async () => { const why = (await ask('Why are you cancelling?'))?.trim(); if (why) run(`${o.path}/cancel?reason=${encodeURIComponent(why.slice(0, 200))}`, 'POST') }}>Cancel delivery</button>}</>}
        {!paying && r.status === 'ACCEPTED' && r.outForDelivery && <button className="primary" onClick={post('delivered')}>Mark delivered</button>}
        {paying && r.status === 'OPEN' && <button onClick={async () => { if (await confirmBox('Withdraw this request?') && await run(o.path, 'DELETE') === true) back() }}>Withdraw request</button>}
      </> : r.status === 'REQUESTED' && <>
        {!paying && <button className="primary" onClick={post('confirm')}>Accept buyer</button>}
        <button onClick={async () => await confirmBox('Cancel this reservation?') && run(`${o.path}/decline`, 'POST')}>{paying ? 'Cancel reservation' : 'Decline'}</button></>}
      {complete && !o.closed && paying && !r.paymentRef && <button className="primary" onClick={() => pay(o.path)}>Pay by QR</button>}
      {!o.closed && !paying && r.paymentRef && !r.received && <><span>Check your bank for ID {r.paymentRef}.</span><button className="primary" onClick={post('received')}>Payment received</button></>}
      {complete && <Stars done={data.rated.includes(o.key)} onRate={async n => { const c = await ask('Add a comment (optional)'); if (c !== null) run(`${o.path}/rating/${n}`, 'POST', { comment: c.slice(0, 500) }) }} />}
    </div>
    </div>
    {other && <aside className="chatbar" aria-label="Order chat"><h2><Avatar user={other} /> Chat with {other.name}</h2>
      <Bubbles msgs={thread} me={user.id} peer={other.id} thread={o.key} />
      <Composer to={other.id} thread={o.key} run={run} /></aside>}
  </article>
}

export function ItemView({ item, user, data, run, track, back }) {
  const [rating, setRating] = useState(null), [busy, setBusy] = useState(false)
  const seller = item.seller
  useEffect(() => { api(`/users/${seller.id}/rating`).then(setRating).catch(() => {}) }, [seller.id])
  const mine = data.sales.find(s => s.item.id === item.id && s.status === 'REQUESTED')
  async function reserve() {
    setBusy(true)
    if (await run(`/items/${item.id}/buy`, 'POST') === true) {
      const sale = (await api('/sales')).find(s => s.item.id === item.id && s.status === 'REQUESTED')
      if (sale) return track('s' + sale.id)
    }
    setBusy(false)
  }
  return <article className="order">
    <div className="order-main detail"><button className="link" onClick={back}>← Back to market</button>
      {item.photo && <img src={'/api/images/' + item.photo} alt={item.title} />}
      <header><h2>{item.title}</h2><strong className="price">₹{item.price}</strong></header>
      <p>{item.description}</p><p className="muted">Sold by {seller.name}{rating?.count ? `, rated ${rating.average.toFixed(1)}` : ''}</p>
      <ItemExtras item={item} mine={seller.id === user.id} run={run} />
      <Reviews user={seller.id} />
      {seller.id !== user.id && <button className="link" onClick={() => report('item', item.id)}>Report listing</button>}
      {mine ? <button className="primary" onClick={() => track('s' + mine.id)}>Track your reservation</button>
        : item.reserved ? <em className="tag">Someone else reserved this</em>
        : <button className="primary" disabled={busy} onClick={reserve}>Reserve and buy</button>}</div>
    <aside className="chatbar" aria-label="Chat with seller"><h2><Avatar user={seller} /> Chat with {seller.name}</h2>
      <Bubbles msgs={data.msgs.filter(m => !m.thread && [m.sender.id, m.recipient.id].includes(seller.id))} me={user.id} peer={seller.id} />
      <Composer to={seller.id} run={run} /></aside>
  </article>
}
