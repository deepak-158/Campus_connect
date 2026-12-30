import { expect, test } from 'vitest'
import { resources, affected } from './live'

const host = { role: 'HOSTELLER' }
const select = (keys, tab = 'home', user = host) => resources(new Set(keys), tab, user)

test('chat bursts refresh messages and notes once, and personal alerts fetch only notes', () => {
  expect(select(['inbox', 'inbox', 'notes'], 'items')).toEqual(['notes', 'msgs'])
  expect(select(['notes'])).toEqual(['notes'])
  expect(select(['me'])).toEqual(['me'])
})

test('only an open marketplace needs a listing refresh', () => {
  expect(select(['items'], 'orders')).toEqual([])
  expect(select(['items'], 'sell')).toEqual(['list'])
  expect(select(['items', 'sales', 'notes'], 'items')).toEqual(['notes', 'sales', 'list'])
  expect(select(['items'], 'items', {role: 'DAY_SCHOLAR'})).toEqual([])
})

test('delivery, rating and search updates do not refetch unrelated resources', () => {
  expect(select(['errands'], 'errands')).toEqual(['errands', 'list'])
  expect(select(affected('/errands/7/accept?eta=30'), 'orders')).toEqual(['errands'])
  expect(select(affected('/sales/4/rating/5'))).toEqual(['rated'])
  expect(select(['list'], 'errands')).toEqual(['list'])
  expect(select(['refresh'], 'admin', {admin: true})).toEqual(['me', 'notes'])
})
