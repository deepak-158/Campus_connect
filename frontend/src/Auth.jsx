import { useEffect, useRef, useState } from 'react'
import { api, setAuth, values } from './api'
import { Field } from './ui'
import { Brand, Icon } from './icons'
import campus from './assets/campus.jpg'

const headings = {
  login: ['Welcome back', 'Sign in to your Campus Connect account.', 'Sign in'],
  register: ['Join your campus', 'Create an account to get started.', 'Create account'],
  google: ['One more detail', 'Choose how you’ll use Campus Connect.', 'Continue with Google'],
  forgot: ['Forgot password?', 'We’ll send a reset code to your email.', 'Send code'],
  reset: ['Check your email', 'Enter the code and choose a new password.', 'Set new password']
}

const RoleSelect = () => <label>I am a<select name="role" id="role"><option value="HOSTELLER">Hosteller</option><option value="DAY_SCHOLAR">Day scholar</option></select></label>
export default function Auth({ onUser }) {
  const [mode, setMode] = useState('login'), [note, setNote] = useState('')
  const [showPassword, setShowPassword] = useState(false), [busy, setBusy] = useState(false)
  const [title, hint, button] = headings[mode]
  const switchTo = next => { pendingGoogle.current = null; setMode(next); setNote(''); setShowPassword(false) }
  const googleButton = useRef(null), pendingGoogle = useRef(null)
  const enter = async r => { setAuth(r.token, r.refresh); onUser(await api('/me')) }
  async function signInWithGoogle(credential, role) {
    setBusy(true)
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
      setNote(x.status === 428 ? '' : x.status === 403 ? 'Use an active Gmail or Google Workspace account, or sign in by email.' : x.message)
    } finally { setBusy(false) }
  }
  useEffect(() => {
    let active = true, script, observer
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
        const container = googleButton.current, panel = container.parentElement
        let previousWidth
        const resize = () => {
          // The Google placeholder is hidden until it has content. Measure the panel instead.
          const width = Math.min(400, panel.clientWidth || 300)
          if (!active || previousWidth === width) return
          previousWidth = width
          container.replaceChildren()
          id.renderButton(container, { theme: 'outline', size: 'large', text: 'continue_with', width })
        }
        resize()
        if (typeof ResizeObserver !== 'undefined') {
          observer = new ResizeObserver(resize)
          observer.observe(panel)
        }
      }
      if (window.google?.accounts?.id) return render()
      script = document.createElement('script')
      script.src = 'https://accounts.google.com/gsi/client'
      script.async = true
      script.onload = render
      script.onerror = unavailable
      document.head.append(script)
    }).catch(unavailable)
    return () => { active = false; observer?.disconnect(); script?.remove() }
  }, [])
  async function submit(e) {
    const v = values(e); setNote(''); setBusy(true)
    try {
      if (mode === 'google') await signInWithGoogle(pendingGoogle.current, v.role)
      else if (mode === 'forgot') { await api('/auth/forgot', 'POST', v); setMode('reset'); setNote('If that account exists, a code was sent.') }
      else if (mode === 'reset') { await api('/auth/reset', 'POST', v); setMode('login'); setNote('Password changed. Sign in.') }
      else await enter(await api('/auth/' + mode, 'POST', v))
    } catch (x) { setNote(x.message) }
    finally { setBusy(false) }
  }
  return <main className="auth">
    <section className="hero">
      <Brand />
      <div className="hero-copy">
        <h1>Your campus,<br />in <span>good</span> hands.</h1>
        <p>Get a delivery, find a second-hand book or sell something to a neighbour.</p>
      </div>
      <img src={campus} alt="" />
    </section>
    <section className="panel">
      <h2>{title}</h2>
      <p className="muted">{hint}</p>
      <div className="google" ref={googleButton} hidden={!['login', 'register'].includes(mode)} />
      <div className="divider">or use email</div>
      <form onSubmit={submit} key={mode}>
        {mode === 'register' && <><Field label="Full name" name="name" autoComplete="name" maxLength={100} /><RoleSelect /></>}
        {mode === 'google' ? <RoleSelect /> : <Field label="Email address" name="email" type="email" placeholder="you@example.com" autoComplete="email" maxLength={100} />}
        {mode === 'reset' && <Field label="Reset code" name="code" autoComplete="one-time-code" />}
        {!['forgot', 'google'].includes(mode) && <div className="password">
          <Field label="Password" name="password" type={showPassword ? 'text' : 'password'} placeholder={mode === 'login' ? 'Enter your password' : 'Create a password'} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} minLength={8} maxLength={100}
            {...(mode !== 'login' && { pattern: '(?=.*[A-Za-z])(?=.*[0-9]).{8,}', title: 'At least 8 characters with a letter and a number' })} />
          <button className="reveal" type="button" onClick={() => setShowPassword(!showPassword)} aria-label={showPassword ? 'Hide password' : 'Show password'}><Icon name={showPassword ? 'hide' : 'eye'} /></button>
          {mode === 'login' && <button type="button" className="link forgot" disabled={busy} onClick={() => switchTo('forgot')}>Forgot password?</button>}
        </div>}
        {['register', 'reset'].includes(mode) && <small className="rule">Use 8 or more characters with at least one letter and one number.</small>}
        {note && <p className="notice" role="status">{note}</p>}
        <button className="primary" disabled={busy}>{busy ? 'Please wait…' : button} <Icon name="next" /></button>
      </form>
      <p className="switch">{mode === 'login' ? 'New here? ' : mode === 'register' ? 'Already a member? ' : ''}
        <button className="link" disabled={busy} onClick={() => switchTo(mode === 'login' ? 'register' : 'login')}>
          {mode === 'login' ? 'Create an account' : mode === 'register' ? 'Sign in' : 'Back to sign in'}
        </button>
      </p>
    </section>
  </main>
}

