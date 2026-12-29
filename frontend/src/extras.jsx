import { useEffect, useState } from 'react'
import { api } from './api'

export default function ItemExtras({ item, mine, run }) {
  const [photos, setPhotos] = useState([]), [saved, setSaved] = useState(false)
  useEffect(() => { api(`/items/${item.id}/photos`).then(setPhotos).catch(() => {}) }, [item])
  useEffect(() => { api('/wishlist').then(ids => setSaved(ids.includes(item.id))).catch(() => {}) }, [item.id])
  const toggle = async () => { if (await run(`/wishlist/${item.id}`, saved ? 'DELETE' : 'POST') === true) setSaved(!saved) }
  return <>
    {photos.length > 0 && <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>{photos.map((p, i) =>
      <img key={p} src={'/api/images/' + p} alt={`${item.title}, photo ${i + 2}`} style={{ width: 120, height: 120, objectFit: 'cover' }} />)}</div>}
    {!mine && <button aria-pressed={saved} onClick={toggle}>{saved ? '♥ Saved' : '♡ Save'}</button>}
  </>
}
