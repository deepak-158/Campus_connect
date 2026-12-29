export let auth = sessionStorage.getItem('auth') || ''
export const setAuth = (t, r) => {
  auth = t ? 'Bearer ' + t : ''; sessionStorage.setItem('auth', auth)
  sessionStorage.setItem('refresh', t ? r : '')
}
let renewing // shared, so parallel requests use the refresh token only once
const renew = () => renewing ||= fetch('/api/auth/refresh', { method: 'POST', headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ refresh: sessionStorage.getItem('refresh') }) })
  .then(async res => {
    if (res.ok) { const r = await res.json(); setAuth(r.token, r.refresh) }
    else if (res.status === 401) { setAuth(''); location.reload() }
    else throw new Error('Server error. Try again.')
  }).finally(() => { renewing = null })
export async function api(path, method = 'GET', body, retried) {
  const used = auth
  const res = await fetch('/api' + path, { method, body: body instanceof FormData ? body : body && JSON.stringify(body),
    headers: { ...(!(body instanceof FormData) && { 'Content-Type': 'application/json' }), ...(used && { Authorization: used }) } })
    .catch(() => { throw new Error('Can’t reach the server. Check your connection and try again.') })
  if (res.status === 401 && used && auth && !retried && !path.startsWith('/auth/')) {
    if (auth === used) await renew()
    return api(path, method, body, true)
  }
  if (!res.ok) throw new Error({ 400: 'Check the fields and try again.', 401: 'Sign-in failed or expired.', 428: 'New here? Choose your role, then use Google again.',
    403: 'Not allowed. If your email isn’t verified, verify it in Profile.', 404: 'Not available. The other person may not have added a payment QR yet.', 429: 'Too many tries. Wait a minute.', 409: 'Someone else got there first, or this has changed.' }[res.status] || 'Server error. Try again.')
  const text = await res.text()
  return text ? JSON.parse(text) : null
}
export const values = e => { e.preventDefault(); return Object.fromEntries(new FormData(e.target)) }
