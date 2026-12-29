// @vitest-environment jsdom
import { afterEach, expect, test, vi } from 'vitest'
import { toOrders } from './orders'
import { api } from './api'

afterEach(() => vi.unstubAllGlobals())
const me = { id: 1 }, other = { id: 2 }
const sale = extra => ({ id: 7, item: { title: 'Lamp', price: 10, seller: other }, buyer: me, status: 'SOLD', ...extra })

test('a sale advances as it is paid and confirmed', () => {
  const done = extra => toOrders({ sales: [sale(extra)], errands: [] }, me)[0].done
  expect(done({ status: 'REQUESTED' })).toBe(1)
  expect(done({})).toBe(2)
  expect(done({ paymentRef: 'abc123' })).toBe(3)
  expect(done({ paymentRef: 'abc123', received: true })).toBe(4)
})
test('open errands of other people are not my orders', () => {
  expect(toOrders({ sales: [], errands: [{ id: 1, requester: other, runner: null }] }, me)).toEqual([])
})
test('a conflict is explained to the user', async () => {
  vi.stubGlobal('fetch', async () => new Response('', { status: 409 }))
  await expect(api('/items/1/buy', 'POST')).rejects.toThrow('Someone else got there first')
})
