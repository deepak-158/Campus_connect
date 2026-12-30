// @vitest-environment jsdom
import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { Avatar, Details, Onboarding } from './profile'

const student = {
  id: 9, name: 'Asha Kapur', email: 'student@example.com', college: '', course: '', branch: '', admissionYear: null,
  avatar: 'https://example.com/avatar', hasGooglePhoto: true, hasCustomPhoto: false, profileComplete: false
}
const profile = { ...student, college: 'Example College', course: 'B.Des', branch: 'Design', admissionYear: 2023, phone: '', profileComplete: true }
let root
const view = async ui => act(async () => { root.render(ui) })
const form = () => document.querySelector('form')
const submit = async () => act(async () => form().requestSubmit())
const choose = async file => {
  const input = document.querySelector('input[type=file]')
  Object.defineProperty(input, 'files', { value: [file], configurable: true })
  await act(async () => { input.dispatchEvent(new Event('change', { bubbles: true })) })
}

beforeEach(() => {
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true)
  vi.stubGlobal('fetch', vi.fn())
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(async () => {
  await act(async () => root.unmount())
  vi.unstubAllGlobals()
  document.body.replaceChildren()
})

test('onboarding pre-fills registration details, validates and saves the owner fields', async () => {
  const update = vi.fn(), later = vi.fn()
  await view(<Onboarding user={student} update={update} later={later} />)
  const fields = form().elements
  expect(fields.name.value).toBe(student.name)
  expect(form().checkValidity()).toBe(false)
  fields.college.value = '  Example College  '
  fields.branch.value = 'Design'
  fields.admissionYear.value = '2023'
  expect(form().checkValidity()).toBe(false)
  fields.course.value = 'B.Des'
  fields.phone.value = 'abc'
  expect(form().checkValidity()).toBe(false)
  fields.phone.value = '+919876543210'
  expect(form().checkValidity()).toBe(true)
  fields.phone.value = ''
  fetch.mockResolvedValueOnce(Response.json(profile))
  await submit()
  expect(fetch.mock.calls[0][0]).toBe('/api/me')
  expect(fetch.mock.calls[0][1].method).toBe('PUT')
  expect(JSON.parse(fetch.mock.calls[0][1].body)).toEqual({ name: student.name, college: profile.college, course: 'B.Des', branch: 'Design', admissionYear: 2023, phone: '' })
  expect(fetch).toHaveBeenCalledOnce()
  expect(update).toHaveBeenCalledWith(profile)
  expect(later).not.toHaveBeenCalled()
})

test('course and branch allow custom entries and admission year accepts calendar years only', async () => {
  await view(<Details user={profile} update={vi.fn()} />)
  const { course, branch, admissionYear } = form().elements
  expect(course.value).toBe('B.Des')
  expect(branch.value).toBe('Design')
  expect(course.list.querySelector('option[value="B.Tech"]')).not.toBeNull()
  expect(branch.list.querySelector('option[value="Mechanical Engineering"]')).not.toBeNull()
  expect(admissionYear.value).toBe('2023')
  const now = new Date().getFullYear()
  for (const invalid of ['', '1899', '2023.5', String(now + 1)]) {
    admissionYear.value = invalid
    expect(form().checkValidity()).toBe(false)
  }
  for (const valid of ['1900', String(now)]) {
    admissionYear.value = valid
    expect(form().checkValidity()).toBe(true)
  }
})

test('finish later dismisses setup without sending incomplete data', async () => {
  const later = vi.fn()
  await view(<Onboarding user={student} later={later} />)
  await act(async () => form().querySelector('button[type=button]').click())
  expect(later).toHaveBeenCalledOnce()
  expect(fetch).not.toHaveBeenCalled()
})

test('photo upload previews locally, rejects invalid files, and can restore the Google photo', async () => {
  const update = vi.fn()
  const custom = { ...profile, avatar: '/api/images/custom', hasCustomPhoto: true }
  vi.stubGlobal('URL', { createObjectURL: vi.fn(() => 'blob:preview'), revokeObjectURL: vi.fn() })
  await view(<Details user={profile} update={update} />)
  await choose(new File(['bad file'], 'bad.txt', { type: 'text/plain' }))
  expect(document.querySelector('[role=alert]').textContent).toContain('JPG or PNG')
  await choose(new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'large.jpg', { type: 'image/jpeg' }))
  expect(document.querySelector('[role=alert]').textContent).toContain('2 MB')
  expect(URL.createObjectURL).not.toHaveBeenCalled()
  await choose(new File(['photo'], 'avatar.png', { type: 'image/png' }))
  expect(document.querySelector('img').getAttribute('src')).toBe('blob:preview')
  expect(fetch).not.toHaveBeenCalled()
  fetch.mockResolvedValueOnce(Response.json(custom)).mockResolvedValueOnce(Response.json(custom))
  await submit()
  expect(fetch.mock.calls[0][0]).toBe('/api/me/avatar')
  expect(fetch.mock.calls[0][1].body.get('file').name).toBe('avatar.png')
  expect(update).toHaveBeenCalledWith(custom)
  expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview')
  await view(<Details user={custom} update={update} />)
  const reset = form().querySelector('button[type="button"]')
  expect(reset.textContent).toBe('Use Google photo')
  fetch.mockResolvedValueOnce(Response.json(profile))
  await act(async () => reset.click())
  expect(fetch).toHaveBeenLastCalledWith('/api/me/avatar', expect.objectContaining({ method: 'DELETE' }))
  expect(update).toHaveBeenLastCalledWith(profile)
})

test('unavailable profile pictures fall back to initials', async () => {
  await view(<Avatar user={student} />)
  const photo = document.querySelector('img')
  expect(photo.getAttribute('referrerpolicy')).toBe('no-referrer')
  await act(async () => photo.dispatchEvent(new Event('error')))
  expect(document.querySelector('.avatar').textContent).toBe('AK')
})

test('admins can edit their name without student fields', async () => {
  await view(<Details user={{ ...student, admin: true }} update={vi.fn()} />)
  expect(form().elements.college).toBeUndefined()
  expect(form().checkValidity()).toBe(true)
})
