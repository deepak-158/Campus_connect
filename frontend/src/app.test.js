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

test('free orders close only when accepted by the seller or delivered', () => {
  const errand = { id: 1, reward: 0, requester: me, runner: other, status: 'DELIVERED' }
  const orders = toOrders({ sales: [sale({ reservedPrice: 0 }), sale({ reservedPrice: 0, status: 'REQUESTED' })],
    errands: [errand, { ...errand, id: 2, status: 'ACCEPTED' }] }, me)
  expect(orders.map(o => o.closed)).toEqual([true, false, true, false])
  expect(orders.every(o => o.free && !o.steps.some(step => step.includes('Payment')))).toBe(true)
})

test('expiry closes a request and refunds take precedence over receipts', () => {
  const [expired, refunded] = toOrders({
    errands: [{ id: 1, requester: me, status: 'OPEN', expired: true, reward: 10 }],
    sales: [sale({ received: true, refunded: true, reservedTitle: 'Original', reservedPrice: 15 })]
  }, me)
  expect(expired.closed).toBe(true)
  expect(refunded.steps[refunded.done - 1]).toBe('Refunded')
  expect(refunded.steps).not.toContain('Confirmed by recipient')
  expect(refunded.closed).toBe(true)
  expect(refunded).toMatchObject({ title: 'Original', amount: 15, closed: true })
})
