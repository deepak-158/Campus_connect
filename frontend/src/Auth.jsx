import { useEffect, useRef, useState } from 'react'
import { api, setAuth, values } from './api'
import { Field } from './ui'
const RoleSelect = () => <label>I am a<select name="role" id="role"><option value="HOSTELLER">Hosteller</option><option value="DAY_SCHOLAR">Day scholar</option></select></label>
export default function Auth({ onUser }) {
  const [mode, setMode] = useState('login'), [note, setNote] = useState('')
  const googleButton = useRef(null), pendingGoogle = useRef(null)
  const enter = async r => { setAuth(r.token, r.refresh); onUser(await api('/me')) }
  async function signInWithGoogle(credential, role) {
    try {
      await enter(await api('/auth/google', 'POST', { credential, role }))
      pendingGoogle.current = null
    } catch (x) {
      if (x.status === 428) {
        pendingGoogle.current = credential
        setMode('google')
      } else if (x.status === 401) {
        pendingGoogle.current = null
        setMode('login')
      }
      setNote(x.status === 403 ? 'Use an active Gmail or Google Workspace account, or sign in by email.' : x.message)
    }
  }
  useEffect(() => {
    let active = true, script
    const unavailable = () => { if (active) setNote('Google sign-in could not load. You can still use email.') }
    api('/auth/config').then(({ googleClientId }) => {
      if (!active || !googleClientId) return
      const render = () => {
        if (!active) return
        const id = window.google?.accounts?.id
        if (!id) return unavailable()
        id.initialize({ client_id: googleClientId, callback: ({ credential }) => {
          if (active) signInWithGoogle(credential, document.getElementById('role')?.value)
        } })
        id.renderButton(googleButton.current, { theme: 'outline', size: 'large', text: 'continue_with' })
      }
      if (window.google?.accounts?.id) return render()
      script = document.createElement('script')
      script.src = 'https://accounts.google.com/gsi/client'
      script.async = true
      script.onload = render
      script.onerror = unavailable
      document.head.append(script)
    }).catch(unavailable)
    return () => { active = false; script?.remove() }
  }, [])
  async function submit(e) {
    const v = values(e); setNote('')
    try {
      if (mode === 'google') await signInWithGoogle(pendingGoogle.current, v.role)
      else if (mode === 'forgot') { await api('/auth/forgot', 'POST', v); setMode('reset'); setNote('If that account exists, a code was sent.') }
      else if (mode === 'reset') { await api('/auth/reset', 'POST', v); setMode('login'); setNote('Password changed. Sign in.') }
      else await enter(await api('/auth/' + mode, 'POST', v))
    } catch (x) { setNote(x.message) }
  }
  return <main className="auth">
    <section className="hero"><p className="eyebrow">VIT Campus Connect</p><h1>The campus, <em>run by</em> its students.</h1>
    <p>Buy from hostel neighbours, or get things brought in by day scholars.</p></section><section className="panel">
    <form onSubmit={submit}>
      {mode === 'register' && <><Field label="Name" name="name" /><RoleSelect /></>}
      {mode === 'google' ? <RoleSelect /> : <Field label="Email" name="email" type="email" />}
      {mode === 'reset' && <Field label="Code" name="code" />}
      {!['forgot', 'google'].includes(mode) && <Field label="Password" name="password" type="password" minLength={8} {...(mode !== 'login' && { pattern: '(?=.*[A-Za-z])(?=.*[0-9]).{8,}', title: 'At least 8 characters with a letter and a number' })} />}
      {note && <p role="status">{note}</p>}
      <button>{{ login: 'Sign in', register: 'Create account', google: 'Continue with Google', forgot: 'Send code', reset: 'Set new password' }[mode]}</button>
    </form>
    <div ref={googleButton} hidden={!['login', 'register'].includes(mode)} />
    {[['login', 'Sign in'], ['register', 'Create an account'], ['forgot', 'Forgot password']].map(([k, t]) =>
      k !== mode && <button key={k} className="link" onClick={() => { pendingGoogle.current = null; setMode(k); setNote('') }}>{t}</button>)}
  </section></main>
}

