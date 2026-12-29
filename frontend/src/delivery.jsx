import { notice } from './dialog'
import { useEffect, useState } from 'react'
import { api } from './api'

const names = { posted: 'Posted', accept: 'Accepted', pickup: 'Picked up', out: 'Out for delivery', cancel: 'Runner cancelled', delivered: 'Delivered' }

export function History({ id, version }) {
  const [list, setList] = useState([])
  useEffect(() => { api(`/errands/${id}/history`).then(setList).catch(() => setList([])) }, [id, version])
  if (!list.length) return null
  return <section><h3>History</h3><ul className="rows">{list.map(e => <li key={e.id}><div>{names[e.action] || e.action}
    <p className="muted">{new Date(e.at).toLocaleString()}{e.etaMinutes && ` · expected by ${new Date(new Date(e.at).getTime() + e.etaMinutes * 60000).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })}`}</p></div></li>)}</ul></section>
}

export function Availability({ host }) {
  const [state, setState] = useState(null)
  const load = () => api('/runners').then(setState).catch(() => {})
  useEffect(() => { load() }, [])
  if (!state) return null
  if (host) return <p className="muted">{state.count} runner(s) marked available</p>
  return <label><input type="checkbox" checked={state.available} onChange={e => api('/runners', 'PUT', { available: e.target.checked }).then(load).catch(x => notice(x.message))} /> I’m available for deliveries</label>
}
