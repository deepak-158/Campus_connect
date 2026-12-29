import { ask, confirmBox } from './dialog'
import { useEffect, useState } from 'react'
import { api } from './api'

// Payment history for one order; a verified entry serves as its receipt.
export default function Payments({ order, version, me, run }) {
  const [list, setList] = useState([])
  useEffect(() => { api('/payments').then(all => setList(all.filter(p => p.orderKey === order))).catch(() => {}) }, [order, version])
  const act = async (p, action, question) => {
    const reason = action === 'refund' ? (await confirmBox(question) ? '' : null) : (await ask(question))?.trim()
    if (reason != null && (action === 'refund' || reason)) run(`/payments/${p.id}/${action}`, 'POST', { reason: reason.slice(0, 200) })
  }
  if (!list.length) return null
  return <section><h3>Payments</h3><ul className="rows">{list.map(p => <li key={p.id}><div>
    <b>{p.status === 'VERIFIED' ? `Receipt #${p.id}` : `Payment #${p.id}`}</b>
    <p className="muted">₹{p.amount} · {p.payer.name} to {p.payee.name} · {p.ref && `UPI ref ${p.ref} · `} {p.status.toLowerCase()} · {new Date(p.updated).toLocaleString()}</p>
    {p.reason && <p>Rejected: {p.reason}</p>}{p.dispute && <p>Disputed: {p.dispute}</p>}{p.resolution && <p>Admin decision: {p.resolution}</p>}</div>
    <span className="actions">
      {p.payee.id === me && p.status === 'SUBMITTED' && <button onClick={() => act(p, 'reject', 'Why are you rejecting this payment?')}>Reject</button>}
      {p.payee.id === me && p.status === 'VERIFIED' && <button onClick={() => act(p, 'refund', 'Have you sent the money back? This marks it refunded.')}>Mark refunded</button>}
      {p.status !== 'PENDING' && !p.dispute && <button onClick={() => act(p, 'dispute', 'What is wrong?')}>Dispute</button>}
    </span></li>)}</ul></section>
}
