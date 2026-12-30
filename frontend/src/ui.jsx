import { confirmBox, notice } from './dialog'
import { report, block } from './safety'
import { useEffect, useRef, useState } from 'react'
import { signal } from './live'
import { api, values } from './api'
import { Icon } from './icons'
export const Field = ({ label, ...p }) => <label>{label}<input required {...p} /></label>

export const Stars = ({ done, onRate }) => done ? <em className="tag">Rated</em> :
  <span className="stars" aria-label="Rate">{[1, 2, 3, 4, 5].map(n => <button key={n} aria-label={`${n} stars`} onClick={() => onRate(n)}>★</button>)}</span>

export const Upload = ({ label, path, run }) => <label>{label}<input type="file" accept="image/png,image/jpeg"
  onChange={e => { const f = new FormData(); f.append('file', e.target.files[0]); run(path, 'POST', f) }} /></label>

export const Empty = ({ title, hint }) => <div className="empty"><Icon name="inbox" /><h2>{title}</h2><p>{hint}</p></div>
export const Skeleton = () => <div aria-busy="true" aria-label="Loading">{[1, 2, 3].map(n => <div key={n} className="skeleton" />)}</div>

const when = at => { const d = new Date(at), time = d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
  return d.toDateString() === new Date().toDateString() ? time : `${d.toLocaleDateString([], { day: 'numeric', month: 'short' })}, ${time}` }

// Messages with one person. Marks theirs as read only while the tab is visible.
export function Bubbles({ msgs, me, peer, thread }) {
  const box = useRef()
  const [online, setOnline] = useState(false), [typing, setTyping] = useState(false)
  useEffect(() => {
    let timer
    setOnline(false); setTyping(false)
    const hear = ({ detail }) => {
      const [kind, id, value] = detail.split(':')
      if (Number(id) !== peer) return
      if (kind === 'online') setOnline(value === 'true')
      else { setTyping(true); clearTimeout(timer); timer = setTimeout(() => setTyping(false), 3000) }
    }
    addEventListener('live', hear); signal('who:' + peer)
    const poll = setInterval(() => signal('who:' + peer), 10000)
    return () => { removeEventListener('live', hear); clearInterval(poll); clearTimeout(timer) }
  }, [peer])
  const unread = msgs.filter(m => m.sender.id === peer && !m.readAt)
  useEffect(() => { box.current.scrollTop = box.current.scrollHeight }, [msgs.length])
  useEffect(() => {
    const mark = () => { if (!document.hidden) new Set(unread.map(m => m.thread || '')).forEach(t => api(`/messages/read/${peer}${t ? `?thread=${t}` : ''}`, 'POST').catch(() => {})) }
    mark(); document.addEventListener('visibilitychange', mark)
    return () => document.removeEventListener('visibilitychange', mark)
  }, [unread.length, peer, thread])
  return <ul className="bubbles" ref={box} aria-live="polite">
    <li className="hint"><button className="link" onClick={() => report('user', peer)}>Report</button> <button className="link" onClick={() => block(peer)}>Block</button></li>
    {(online || typing) && <li className="hint" role="status">{typing ? 'Typing…' : 'Online'}</li>}
    {!msgs.length && <li className="hint">No messages yet. Say hello.</li>}
    {msgs.map(m => <li key={m.id} className={m.sender.id === me ? 'mine' : ''}><p>{m.deleted ? <em>Message removed</em> : m.image ? <a href={'/api/images/' + m.image} target="_blank" rel="noreferrer"><img src={'/api/images/' + m.image} alt="Shared photo" style={{ maxWidth: '100%', maxHeight: 200 }} /></a> : m.text}</p>
      <small><time dateTime={m.at}>{when(m.at)}</time>{m.sender.id === me && (m.readAt
        ? <span className="read" title={`Read ${when(m.readAt)}`}> ✓✓ Read</span> : <span>{m.deliveredAt ? ' ✓✓ Delivered' : ' ✓ Sent'}</span>)}
        {m.sender.id === me && !m.deleted && <button className="link" onClick={async () => await confirmBox('Remove this message for both of you?') && api(`/messages/${m.id}`, 'DELETE').catch(x => notice(x.message))}>Unsend</button>}</small></li>)}
  </ul>
}

export function Composer({ to, thread, run }) {
  const last = useRef(0)
  const typed = () => { if (Date.now() - last.current > 2000) { last.current = Date.now(); signal('typing:' + to) } }
  const picture = async e => {
    const input = e.target, file = input.files[0]
    if (!file) return
    if (file.size > 2 * 1024 * 1024) notice('Choose an image under 2 MB.')
    else { const body = new FormData(); body.append('file', file); await run(`/messages/${to}/image${thread ? `?thread=${thread}` : ''}`, 'POST', body) }
    input.value = ''
  }
  async function send(e) {
    const v = values(e), f = e.target, b = f.querySelector('button:not([type=button])')
    b.disabled = true // stops double sends
    if (await run(`/messages/${to}${thread ? `?thread=${thread}` : ''}`, 'POST', v) === true) f.reset()
    b.disabled = false
  }
  return <form key={`${to}${thread}`} className="composebar" onSubmit={send}>
    <label className="attach" title="Send a photo">＋<input type="file" className="sr" aria-label="Send a photo" accept="image/png,image/jpeg" onChange={picture} /></label>
    <input name="text" onChange={typed} aria-label="Message" placeholder="Write a message" maxLength={1000} autoComplete="off" required /><button>Send</button></form>
}
