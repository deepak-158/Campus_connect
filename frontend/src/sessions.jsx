import { confirmBox, notice } from './dialog'
import { useEffect, useState } from 'react'
import { api } from './api'

function deviceSummary(value = '') {
  const browser = /Edg\//.test(value) ? 'Edge' : /Firefox|FxiOS/.test(value) ? 'Firefox'
    : /Chrome|CriOS/.test(value) ? 'Chrome' : /Safari/.test(value) ? 'Safari' : 'Browser'
  const platform = value.match(/Android|iPhone|iPad|Windows|Macintosh|Linux/i)?.[0]
  return platform ? browser + ' on ' + (platform === 'Macintosh' ? 'Mac' : platform) : browser
}

export default function Sessions() {
  const [list, setList] = useState([])
  const load = () => api('/me/sessions').then(setList).catch(() => {})
  useEffect(() => { load() }, [])
  return <section><h3>Signed-in devices</h3><ul className="rows">{list.map(s => <li key={s.id}><div>
    <details><summary>{deviceSummary(s.device)}</summary><small>{s.device}</small></details>
    <p className="muted">Since {new Date(s.created).toLocaleString()}</p></div>
    <button onClick={async () => await confirmBox('Sign this device out? If it is this one, you will need to sign in again.') && api(`/me/sessions/${s.id}`, 'DELETE').then(load).catch(e => notice(e.message))}>Sign out</button></li>)}</ul></section>
}
