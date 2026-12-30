// @vitest-environment jsdom
import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, expect, test, vi } from 'vitest'
import Auth from './Auth'
import { setAuth } from './api'

afterEach(() => {
  vi.unstubAllGlobals()
  setAuth('')
  document.body.replaceChildren()
})

test('Google sign-in loads the runtime client ID and reuses the credential after role selection', async () => {
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true)
  const initialize = vi.fn(), renderButton = vi.fn()
  vi.stubGlobal('google', { accounts: { id: { initialize, renderButton } } })
  const requests = []
  const user = { id: 5, role: 'DAY_SCHOLAR' }
  vi.stubGlobal('fetch', async (path, init) => {
    if (path === '/api/auth/config') return Response.json({ googleClientId: 'test-id' })
    if (path === '/api/me') return Response.json(user)
    if (path !== '/api/auth/google') throw new Error(path)
    const body = JSON.parse(init.body)
    requests.push(body)
    return body.role ? Response.json({ token: 'test', refresh: 'test' }) : new Response('', { status: 428 })
  })
  const onUser = vi.fn()
  const root = createRoot(document.body.appendChild(document.createElement('div')))
  try {
    await act(async () => root.render(<Auth onUser={onUser} />))
    expect(renderButton).toHaveBeenCalledOnce()
    const options = initialize.mock.calls[0][0]
    expect(options.client_id).toBe('test-id')
    await act(async () => options.callback({ credential: 'sample' }))
    expect(document.querySelector('input[type=password]')).toBeNull()
    expect(document.querySelector('.google').hidden).toBe(true)
    document.querySelector('select').value = user.role
    await act(async () => document.querySelector('form').requestSubmit())
    expect(requests).toEqual([{ credential: 'sample' }, { credential: 'sample', role: user.role }])
    expect(onUser).toHaveBeenCalledWith(user)
  } finally { await act(async () => root.unmount()) }
})
