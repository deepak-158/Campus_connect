export const live = { ws: null }
export const signal = m => live.ws?.readyState === 1 && live.ws.send(m)

// A single batch can contain several writes to the same resource.
export function resources(events, tab, user) {
  const all = events.has('refresh')
  const needs = key => all || events.has(key)
  const result = []
  if (needs('me')) result.push('me')
  if (needs('notes') || events.has('inbox')) result.push('notes')
  if (user.admin) return result
  if (needs('msgs') || events.has('inbox')) result.push('msgs')
  for (const key of ['errands', 'sales', 'rating', 'rated']) {
    if (needs(key) && (key !== 'sales' || user.role === 'HOSTELLER')) result.push(key)
  }
  if ((tab === 'errands' && (needs('errands') || events.has('list'))) ||
      (['items', 'sell'].includes(tab) && user.role === 'HOSTELLER' && (needs('items') || events.has('list')))) {
    result.push('list')
  }
  return result
}

// Also works when a socket is unavailable and the initiating browser must refresh itself.
export function affected(path) {
  if (path.startsWith('/messages')) return ['inbox']
  if (path.startsWith('/notes')) return ['notes']
  if (path.startsWith('/me')) return ['me']
  if (path.includes('/rating/')) return ['rated']
  if (path.startsWith('/errands')) return ['errands']
  if (path.startsWith('/payments')) return ['sales', 'errands']
  if (path.startsWith('/sales') || path.endsWith('/buy')) return ['sales', 'items']
  if (path.startsWith('/items') || path.startsWith('/wishlist')) return ['items']
  return []
}
