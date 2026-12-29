export const live = { ws: null }
export const signal = m => live.ws?.readyState === 1 && live.ws.send(m)
