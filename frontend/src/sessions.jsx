import { confirmBox, notice } from './dialog'
import { useEffect, useState } from 'react'
import { api } from './api'

export default function Sessions() {
  const [list, setList] = useState([])
  const load = () => api('/me/sessions').then(setList).catch(() => {})
  useEffect(() => { load() }, [])
  return <section><h3>Signed-in devices</h3><ul className="rows">{list.map(s => <li key={s.id}><div>{s.device}<p className="muted">Since {new Date(s.created).toLocaleString()}</p></div>
    <button onClick={async () => await confirmBox('Sign this device out? If it is this one, you will need to sign in again.') && api(`/me/sessions/${s.id}`, 'DELETE').then(load).catch(e => notice(e.message))}>Sign out</button></li>)}</ul></section>
}
