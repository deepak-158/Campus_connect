// Native <dialog>: traps focus, closes on Escape and returns focus afterwards
function open(message, { input, cancel = true, value = '' } = {}) {
  return new Promise(done => {
    const d = document.createElement('dialog'), f = document.createElement('form'), l = document.createElement('label'), row = document.createElement('div')
    f.method = 'dialog'; l.textContent = message; row.className = 'actions'
    let box
    if (input) { box = document.createElement('input'); box.value = value; box.maxLength = 500; l.append(box) }
    const button = (text, v) => { const b = document.createElement('button'); b.textContent = text; b.value = v; return b }
    const ok = button('OK', 'ok'); row.append(ok)
    if (cancel) { const no = button('Cancel', ''); no.type = 'button'; no.onclick = () => d.close(''); row.append(no) }
    f.append(l, row); d.append(f); document.body.append(d)
    d.onclose = () => { const yes = d.returnValue === 'ok'; d.remove(); done(input ? (yes ? box.value : null) : yes) }
    d.showModal()
  })
}
export const ask = (message, value) => open(message, { input: true, value })
export const confirmBox = message => open(message)
export const notice = message => open(message, { cancel: false })
