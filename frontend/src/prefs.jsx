import { notice } from './dialog'
import { useEffect, useState } from 'react'
import { api } from './api'

export default function Prefs() {
  const [p, setP] = useState(null)
  useEffect(() => { api('/me/prefs').then(setP).catch(() => {}) }, [])
  if (!p) return null
  const toggle = k => { const next = { ...p, [k]: !p[k] }; api('/me/prefs', 'PUT', next).then(() => setP(next)).catch(e => notice(e.message)) }
  return <section><h3>Alerts</h3>{[['muteChat', 'New messages'], ['muteRatings', 'New ratings']].map(([k, t]) =>
    <label key={k}><span><input type="checkbox" style={{ width: 'auto' }} checked={!p[k]} onChange={() => toggle(k)} /> {t}</span></label>)}</section>
}
