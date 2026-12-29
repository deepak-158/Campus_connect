import { useEffect, useState } from 'react'
import { api } from './api'
import { report } from './safety'

export default function Reviews({ user }) {
  const [list, setList] = useState([])
  useEffect(() => { api(`/users/${user}/reviews`).then(setList).catch(() => {}) }, [user])
  if (!list.length) return null
  return <section><h3>Reviews</h3><ul className="rows">{list.map(r => <li key={r.id}><div>{'★'.repeat(r.stars)} {r.comment}<p className="muted">{r.from}</p></div><button className="link" onClick={() => report('review', r.id)}>Report</button></li>)}</ul></section>
}
