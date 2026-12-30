import { useEffect, useState } from 'react'
import { api, values } from './api'
import { Field, Upload, Empty, Bubbles, Composer } from './ui'
import { Avatar } from './profile'
import { Icon } from './icons'
export function Pay({ target, close, run }) {
  const [info, setInfo] = useState(null), [note, setNote] = useState('')
  useEffect(() => { api(target + '/payment').then(setInfo).catch(x => setNote(x.message)) }, [target])
  return <dialog ref={d => { if (d && !d.open) d.showModal() }} onClose={close} className="modal" aria-label="Payment"><div>
    {info && <><h2>Pay {info.name}</h2><p className="amount">₹{info.amount}</p>
      <img src={'/api/images/' + info.qr} alt={`UPI QR code of ${info.name}`} />
      <p>Scan with any UPI app. Check the name in the app before paying.</p></>}
    {!note && !info && <p role="status">Loading payment details…</p>}
    {note && <p role="alert">{note}</p>}
    {info && <form onSubmit={async e => {
      const v = values(e)
      if (await run(target + '/paid', 'POST', v)) close()
      else setNote('Payment details could not be saved. Check the transaction ID and try again.')
    }}>
      <Field label="UPI transaction ID" name="ref" minLength={6} maxLength={40} /><button className="primary">I have paid</button></form>}
    <button autoFocus onClick={close}>Close</button></div></dialog>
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
  if (!chats.length && !current) return <Empty title="No conversations yet" hint="Start a chat from an order or an item in the market." />
  return <section className={current ? 'chat open' : 'chat'}>
    <nav aria-label="Conversations">{chats.map(c => <button key={c.key} className="convo" aria-pressed={current?.key === c.key} onClick={() => select(c)}>
      <Avatar user={c.p} />
      <b>{c.p.name}{c.unread > 0 && <span className="badge">{c.unread}</span>}</b>
      <small>{c.thread ? order(c)?.title || 'Closed order' : 'General'}</small>
      <small>{c.last.sender.id === user.id && 'You: '}{c.last.image ? 'Photo' : c.last.text}</small></button>)}</nav>
    <div className="thread">{!current ? <p>{chats.length ? 'Pick a conversation.' : 'Chats from your orders and the market appear here.'}</p> : <>
      <header><button className="link back" onClick={() => { setOld(null); setPeer(null) }}>← All chats</button><Avatar user={current.p} /><h2>{current.p.name}</h2></header>
      <Bubbles msgs={current.list} me={user.id} peer={current.p.id} thread={current.thread} />
      {closed ? <p>This order has closed, so the chat is read-only.</p> :
        <Composer to={current.p.id} run={run} />}</>}</div>
  </section>
}

export function Profile({ user, run }) {
  const send = (path, method) => e => { const v = values(e); run(path, method, v) }
  return <>
    <section><h3>Email address</h3>
      <p>{user.email}</p>
      {user.emailVerified ? <p className="saved"><Icon name="check" /> Verified</p> :
        <form onSubmit={send('/me/verify/email', 'POST')}>
          <Field label="Verification code" name="code" autoComplete="one-time-code" />
          <div className="actions"><button className="primary">Verify email</button>
            <button type="button" onClick={() => run('/me/code/email', 'POST')}>Send code</button></div>
        </form>}
    </section>
    {!user.admin && <section><h3>Receive payments</h3><p className="muted">Share a UPI QR code with students paying for your deliveries or sales.</p>
      <Upload label="Upload UPI QR code" path="/me/qr" run={run} /></section>}
  </>
}

