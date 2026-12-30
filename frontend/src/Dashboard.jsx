import { Icon } from './icons'
import { Todo, toOrders } from './orders'
import campus from './assets/campus.jpg'

export default function Dashboard({ user, data, go, track, create }) {
  const host = user.role === 'HOSTELLER'
  const open = data.errands.filter(e => e.status === 'OPEN' && !e.expired).length
  const orders = toOrders(data, user)
  const active = orders.filter(o => !o.closed)
  const delivered = data.errands.filter(e => e.status === 'DELIVERED').length
  const score = data.rating
  return <>
    <section className="welcome">
      <div>
        <h2>Hi, {user.name.trim().split(' ')[0]}!</h2>
        <p>{host ? 'What do you need on campus today?' : 'Heading to campus? Pick up a delivery on your way and earn a reward.'}</p>
        <button className="primary" onClick={() => host ? create('errands') : go('errands')}>
          {host ? 'Request a delivery' : 'Find a delivery'} <Icon name="next" />
        </button>
      </div>
      <img src={campus} alt="" />
    </section>
    <div className="shortcuts">
      {(host ? [
        ['items', 'Browse the market', 'Shop from hostel neighbours'],
        ['sell', 'Sell an item', 'Find a new home for your things'],
        ['orders', 'Track orders', active.length ? active.length + ' active' : 'View purchases and deliveries']
      ] : [
        ['orders', 'Track orders', active.length ? active.length + ' active' : 'View your delivery history'],
        ['chat', 'Messages', 'Catch up with students']
      ]).map(([key, title, help]) =>
        <button key={key} onClick={() => key === 'sell' ? create(key) : go(key)}>
          <Icon name={key} /><span><b>{title}</b><small>{help}</small></span><Icon name="next" />
        </button>)}
    </div>
    <Todo user={user} data={data} open={track} />
    <section className="overview">
      <h2>Delivery overview</h2>
      <ul className="stats">{[
        [host ? 'Waiting for pickup' : 'Open to pick up', open],
        ['In progress', data.errands.filter(e => e.status === 'ACCEPTED').length],
        ['Delivered', delivered],
        [score.count ? score.count + (score.count === 1 ? ' review' : ' reviews') : 'No reviews yet', score.count ? score.average.toFixed(1) : '–']
      ].map(([label, count], i) => <li key={label}><strong>{i === 3 && <Icon name="star" />}{count}</strong><span>{label}</span></li>)}</ul>
    </section>
  </>
}
