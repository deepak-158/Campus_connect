import { useEffect, useState } from 'react'
import { api, values } from './api'
import { Field, Stars, Upload, Empty, Bubbles, Composer } from './ui'
export function Pay({ target, close, run }) {
  const [info, setInfo] = useState(null), [note, setNote] = useState('')
  useEffect(() => { api(target + '/payment').then(setInfo).catch(x => setNote(x.message)) }, [target])
  return <dialog ref={d => { if (d && !d.open) d.showModal() }} onClose={close} className="modal" aria-label="Payment"><div>
    {info && <><h2>Pay {info.name}</h2><p className="amount">₹{info.amount}</p>
      <img src={'/api/images/' + info.qr} alt={`UPI QR code of ${info.name}`} />
      <p>Scan with any UPI app. Check the name in the app before paying.</p></>}
    {note && <p role="alert">{note}</p>}
    {info && <form onSubmit={async e => { const v = values(e); if (await run(target + '/paid', 'POST', v)) close() }}>
      <Field label="UPI transaction ID" name="ref" minLength={6} maxLength={40} /><button className="primary">I have paid</button></form>}
    <button autoFocus onClick={close}>Close</button></div></dialog>
}

export function Orders({ user, sales, rated, run, chat, pay }) {
  if (!sales.length) return <Empty title="No orders yet" hint="Open an item in the marketplace and request it." />
  return <ul className="rows">{sales.map(s => {
    const selling = s.item.seller.id === user.id, other = selling ? s.buyer : s.item.seller
    return <li key={s.id}><div><h2>{s.item.title}</h2><p>{selling ? 'Buyer' : 'Seller'}: {other.name}{s.paymentRef && `. Payment ID ${s.paymentRef}, check your bank before handing over`}</p></div>
      <em className="tag">{s.status.toLowerCase()}</em><strong>₹{s.item.price}</strong>
      <button onClick={() => chat(other)}>Message</button>
      {s.status === 'REQUESTED' && <>{selling && <button className="primary" onClick={() => run(`/sales/${s.id}/confirm`, 'POST')}>Confirm sale</button>}
        <button onClick={() => run(`/sales/${s.id}/decline`, 'POST')}>{selling ? 'Decline' : 'Cancel request'}</button></>}
      {s.status === 'SOLD' && !selling && !s.paymentRef && <button className="primary" onClick={() => pay(`/sales/${s.id}`)}>Pay</button>}
      {s.status === 'SOLD' && <Stars done={rated.includes('s' + s.id)} onRate={n => run(`/sales/${s.id}/rating/${n}`, 'POST')} />}</li>
  })}</ul>
}

// Every conversation, one per person per order (plus general chats).
export function Chat({ user, peer, setPeer, run, msgs, orders, track }) {
  const [old, setOld] = useState(null) // key of a chat whose order has closed
  const other = m => m.sender.id === user.id ? m.recipient : m.sender
  const all = new Map()
  for (const m of msgs) {
    const p = other(m), key = `${m.thread || ''}:${p.id}`
    const c = all.get(key) || { key, p, thread: m.thread, list: [], unread: 0 }
    c.list.push(m); c.last = m
    if (m.recipient.id === user.id && !m.readAt) c.unread++
    all.set(key, c)
  }
  const order = c => orders.find(o => o.key === c.thread && [o.payer.id, o.payee?.id].includes(c.p.id))
  const chats = [...all.values()].sort((a, b) => b.last.id - a.last.id)
  const closed = all.get(old)
  const current = closed || (peer && (all.get(`:${peer.id}`) || { p: peer, list: [] }))
  function select(c) {
    if (c.thread && order(c)) return track(c.thread)
    setOld(c.thread ? c.key : null); setPeer(c.thread ? null : c.p)
  }
  return <section className={current ? 'chat open' : 'chat'}>
    <nav aria-label="Conversations">{chats.map(c => <button key={c.key} className="convo" aria-pressed={current?.key === c.key} onClick={() => select(c)}>
      <b>{c.p.name}{c.unread > 0 && <span className="badge">{c.unread}</span>}</b>
      <small>{c.thread ? order(c)?.title || 'Closed order' : 'General'}</small>
      <small>{c.last.sender.id === user.id && 'You: '}{c.last.image ? 'Photo' : c.last.text}</small></button>)}</nav>
    <div className="thread">{!current ? <p>{chats.length ? 'Pick a conversation.' : 'Chats from your orders and the market appear here.'}</p> : <>
      <header><button className="link back" onClick={() => { setOld(null); setPeer(null) }}>← All chats</button><h2>{current.p.name}</h2></header>
      <Bubbles msgs={current.list} me={user.id} peer={current.p.id} thread={current.thread} />
      {closed ? <p>This order has closed, so the chat is read-only.</p> :
        <Composer to={current.p.id} run={run} />}</>}</div>
  </section>
}

export function Profile({ user, run }) {
  const send = (path, method) => e => { const v = values(e); run(path, method, v) }
  return <section>
    {!user.admin && <div className="row"><Upload label="Your UPI QR, shown to people who owe you" path="/me/qr" run={run} /></div>}
    <form className="row" onSubmit={send('/me', 'PUT')}>
      <Field label="Name" name="name" defaultValue={user.name} /><Field label="Phone" name="phone" minLength={10} defaultValue={user.phone} /><button>Save profile</button></form>
    {['email'].map(t => user[t + 'Verified'] ? <p key={t}>Your {t} is verified.</p> :
      <form key={t} className="row" onSubmit={send('/me/verify/' + t, 'POST')}>
        <Field label={`Code for your ${t}`} name="code" /><button>Verify {t}</button>
        <button type="button" onClick={() => run('/me/code/' + t, 'POST')}>Send code</button></form>)}
  </section>
}

