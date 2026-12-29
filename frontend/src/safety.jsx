import { ask, confirmBox, notice } from './dialog'
import { useEffect, useState } from 'react'
import { api } from './api'

export const report = async (type, id) => {
  const reason = (await ask('Why are you reporting this?'))?.trim()
  if (reason) api(`/reports/${type}/${id}`, 'POST', { reason: reason.slice(0, 200) }).then(() => notice('Report sent.')).catch(e => notice(e.message))
}
export const block = async id => await confirmBox('Block this person? Neither of you can message the other.') &&
  api(`/blocks/${id}`, 'POST').then(() => notice('Blocked. You can undo this in Profile.')).catch(e => notice(e.message))

export function Blocked() {
  const [list, setList] = useState([])
  const load = () => api('/blocks').then(setList).catch(() => {})
  useEffect(() => { load() }, [])
  if (!list.length) return null
  return <section><h3>Blocked people</h3><ul className="rows">{list.map(u => <li key={u.id}><div>{u.name}</div>
    <button onClick={() => api(`/blocks/${u.id}`, 'DELETE').then(load).catch(e => notice(e.message))}>Unblock</button></li>)}</ul></section>
}
