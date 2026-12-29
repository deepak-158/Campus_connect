import { useEffect, useState } from 'react'
import { api, setAuth, values } from './api'
import { Field } from './ui'
const gid = import.meta.env.VITE_GOOGLE_CLIENT_ID
const RoleSelect = () => <label>I am a<select name="role" id="role"><option value="HOSTELLER">Hosteller</option><option value="DAY_SCHOLAR">Day scholar</option></select></label>
export default function Auth({ onUser }) {
  const [mode, setMode] = useState('login'), [note, setNote] = useState('')
  const enter = async r => { setAuth(r.token, r.refresh); onUser(await api('/me')) }
  useEffect(() => {
    if (!gid) return
    const s = document.createElement('script'); s.src = 'https://accounts.google.com/gsi/client'
    s.onload = () => {
      google.accounts.id.initialize({ client_id: gid, callback: ({ credential }) => {
        const role = document.getElementById('role')?.value // present only on the sign-up view
        api('/auth/google', 'POST', { credential, ...(role && { role }) }).then(enter)
          .catch(x => { setNote(x.message); if (x.message.startsWith('New here')) setMode('register') })
      } })
      google.accounts.id.renderButton(document.getElementById('g'), {})
    }
    document.head.append(s)
    return () => s.remove()
  }, [])
  async function submit(e) {
    const v = values(e); setNote('')
    try {
      if (mode === 'forgot') { await api('/auth/forgot', 'POST', v); setMode('reset'); setNote('If that account exists, a code was sent.') }
      else if (mode === 'reset') { await api('/auth/reset', 'POST', v); setMode('login'); setNote('Password changed. Sign in.') }
      else await enter(await api('/auth/' + mode, 'POST', v))
    } catch (x) { setNote(x.message) }
  }
  return <main className="auth">
    <section className="hero"><p className="eyebrow">VIT Campus Connect</p><h1>The campus, <em>run by</em> its students.</h1>
    <p>Buy from hostel neighbours, or get things brought in by day scholars.</p></section><section className="panel">
    <form onSubmit={submit}>
      {mode === 'register' && <><Field label="Name" name="name" /><RoleSelect /></>}
      <Field label="Email" name="email" type="email" />
      {mode === 'reset' && <Field label="Code" name="code" />}
      {mode !== 'forgot' && <Field label="Password" name="password" type="password" minLength={8} {...(mode !== 'login' && { pattern: '(?=.*[A-Za-z])(?=.*[0-9]).{8,}', title: 'At least 8 characters with a letter and a number' })} />}
      {note && <p role="status">{note}</p>}
      <button>{{ login: 'Sign in', register: 'Create account', forgot: 'Send code', reset: 'Set new password' }[mode]}</button>
    </form>
    <div id="g" />
    {[['login', 'Sign in'], ['register', 'Create an account'], ['forgot', 'Forgot password']].map(([k, t]) =>
      k !== mode && <button key={k} className="link" onClick={() => { setMode(k); setNote('') }}>{t}</button>)}
  </section></main>
}

