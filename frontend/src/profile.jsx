import { useEffect, useState } from 'react'
import { api, values } from './api'
import { Brand, Icon } from './icons'
import { Field } from './ui'

const courses = ['B.Tech', 'M.Tech', 'B.E.', 'M.E.', 'B.Sc', 'M.Sc', 'BCA', 'MCA', 'BBA', 'MBA', 'B.Com', 'M.Com', 'BA', 'MA', 'B.Arch', 'MBBS', 'PhD']
const branches = ['Computer Science', 'Computer Science and Engineering', 'Information Technology', 'Mechanical Engineering',
  'Electrical Engineering', 'Electronics and Communication Engineering', 'Civil Engineering', 'Chemical Engineering',
  'Biotechnology', 'Artificial Intelligence', 'Data Science', 'Mathematics', 'Physics', 'Commerce', 'Finance', 'Marketing']

export function Avatar({ user, preview }) {
  const [failed, setFailed] = useState('')
  const url = preview || user.avatar
  const initials = (user.name || '').trim().split(/\s+/).slice(0, 2).map(part => part[0]).join('').toUpperCase()
  return <span className="avatar" aria-hidden="true">
    {url && url !== failed
      ? <img src={url} referrerPolicy="no-referrer" alt="" onError={() => setFailed(url)} />
      : initials || <Icon name="profile" />}
  </span>
}

export function Details({ user, update, later }) {
  const [file, setFile] = useState(null), [preview, setPreview] = useState('')
  const [busy, setBusy] = useState(false), [error, setError] = useState(''), [status, setStatus] = useState('')
  useEffect(() => {
    if (!file) { setPreview(''); return }
    const url = URL.createObjectURL(file)
    setPreview(url)
    return () => URL.revokeObjectURL(url)
  }, [file])
  function choose(e) {
    const photo = e.target.files[0]
    if (!photo) return
    e.target.value = ''
    setStatus('')
    if (!['image/png', 'image/jpeg'].includes(photo.type) || !photo.size || photo.size > 2 * 1024 * 1024) {
      setError('Choose a JPG or PNG photo up to 2 MB.')
      return
    }
    setError(''); setFile(photo)
  }
  async function resetPhoto() {
    if (file) { setFile(null); setError(''); return }
    setBusy(true); setError(''); setStatus('')
    try {
      update(await api('/me/avatar', 'DELETE'))
      setStatus('Uploaded photo removed.')
    } catch (x) { setError(x.message) }
    finally { setBusy(false) }
  }
  async function save(e) {
    const fields = values(e)
    for (const key in fields) fields[key] = fields[key].trim()
    if (!fields.name || (!user.admin && (!fields.college || !fields.course || !fields.branch || !fields.admissionYear))) {
      setError('Please fill in all required details.')
      return
    }
    if (!user.admin) fields.admissionYear = Number(fields.admissionYear)
    setError(''); setStatus(''); setBusy(true)
    try {
      if (file) {
        const body = new FormData()
        body.append('file', file)
        update(await api('/me/avatar', 'POST', body))
        setFile(null)
      }
      update(await api('/me', 'PUT', fields))
      setStatus('Profile saved.')
    } catch (x) { setError(x.message) }
    finally { setBusy(false) }
  }
  return <form className="details" onSubmit={save}>
    <div>
      {later ? <h1>Make it yours</h1> : <h2>Personal details</h2>}
      <p className="muted">Students can see your name and photo. Your other details stay private.</p>
    </div>
    <div className="photo">
      <Avatar user={user} preview={preview} />
      <div>
        <div className="actions">
          <label className="file-picker"><Icon name="upload" /> {file || user.avatar ? 'Change photo' : 'Add photo'}
            <input type="file" className="sr" disabled={busy} accept="image/jpeg,image/png" onChange={choose} />
          </label>
          {(file || user.hasCustomPhoto) && <button className="link" type="button" disabled={busy} onClick={resetPhoto}>
            {file ? 'Undo' : user.hasGooglePhoto ? 'Use Google photo' : 'Remove photo'}
          </button>}
        </div>
        <small>{file ? 'Preview only. Save to upload.' : 'Optional · JPG or PNG up to 2 MB'}</small>
      </div>
    </div>
    <div className="fields">
      <Field label="Full name" name="name" autoComplete="name" maxLength={100} defaultValue={user.name} />
      {!user.admin && <>
        <Field label="College or university" name="college" autoComplete="organization" maxLength={150} defaultValue={user.college} />
        <Field label="Course" name="course" maxLength={100} defaultValue={user.course} list="courses" placeholder="e.g. B.Tech" />
        <datalist id="courses">{courses.map(course => <option key={course} value={course} />)}</datalist>
        <Field label="Branch" name="branch" maxLength={100} defaultValue={user.branch} list="branches" placeholder="e.g. Computer Science" />
        <datalist id="branches">{branches.map(branch => <option key={branch} value={branch} />)}</datalist>
        <Field label="Admission year" name="admissionYear" type="number" inputMode="numeric" min={1900} max={new Date().getFullYear()}
          step={1} defaultValue={user.admissionYear ?? ''} placeholder="e.g. 2023" />
      </>}
      <Field label="Phone (optional)" name="phone" type="tel" required={false} autoComplete="tel" maxLength={16}
        pattern="\+?[0-9]{10,15}" title="10 to 15 digits, optionally starting with +" defaultValue={user.phone} placeholder="10–15 digits" />
    </div>
    {error && <p role="alert">{error}</p>}
    {status && <p className="saved" role="status">{status}</p>}
    <div className="actions">
      <button className="primary" disabled={busy}>{busy ? 'Saving…' : later ? 'Save and continue' : 'Save profile'} <Icon name={later ? 'next' : 'check'} /></button>
      {later && <button className="link" disabled={busy} type="button" onClick={later}>Finish later</button>}
    </div>
  </form>
}

export function Onboarding({ signOut, ...props }) {
  return <main className="onboarding">
    <header><Brand /><button className="link" onClick={signOut}>Sign out</button></header>
    <Details {...props} />
  </main>
}
