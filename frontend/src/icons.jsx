const paths = {
  admin: 'M12 3l8 3v6c0 5-4 8-8 9-4-1-8-4-8-9V6zM8 12l3 3 5-6',
  home: 'M3 10l9-7 9 7v9a2 2 0 0 1-2 2h-5v-8h-4v8H5a2 2 0 0 1-2-2z',
  errands: 'M3 7l9-4 9 4v10l-9 4-9-4zM3 7l9 4 9-4M12 11v10M8 5l9 4v4',
  items: 'M4 8h16l1 11q0 2-2 2H5q-2 0-2-2zM8 11V7a4 4 0 0 1 8 0v4',
  sell: 'M12 8v8M8 12h8M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0',
  orders: 'M5 3h14v18l-3-2-4 2-4-2-3 2zM9 8h6M9 12h4',
  chat: 'M8 11h8M21 11a9 8 0 0 1-9 8H9l-6 2 1.5-6A9 8 0 1 1 21 11z',
  notes: 'M5.5 14v-4a6.5 6.5 0 0 1 13 0v4l2 3v1h-17v-1zM10 21h4M12 2v1',
  profile: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8M4 21c1-7 15-7 16 0',
  exit: 'M10 4H4v16h6M10 12h11m-5-5 5 5-5 5',
  next: 'M4 12h16M14 6l6 6-6 6',
  upload: 'M4 15v5h16v-5M12 15V3m-5 5 5-5 5 5',
  inbox: 'M3 13l4-9h10l4 9v7H3zM3 13h5l1 3h6l1-3h5',
  eye: 'M2 12Q12-3 22 12 12 27 2 12M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0',
  hide: 'M3 3l18 18M3 10l-1 2q5 8 13 7M8 6q7-4 14 6l-3 4',
  check: 'M4 12l5 5L20 6',
  star: 'M12 2l3 7 7 1-5 5 1 7-6-4-6 4 1-7-5-5 7-1z',
  pin: 'M12 22Q4 14 4 10a8 8 0 1 1 16 0q0 4-8 12M15 10a3 3 0 1 1-6 0 3 3 0 0 1 6 0'
}
export const Icon = ({ name }) => <svg className="icon" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d={paths[name]} /></svg>

export const Brand = () => <span className="brand">
  <svg viewBox="0 0 42 42" aria-hidden="true" fill="currentColor">
    <path d="M1 14 21 3l20 11-20 11Z" />
    <path d="M6 21v10l15 8 15-8V21l-15 8Z" />
    <circle cx="38" cy="26" r="4" fill="#ee842f" />
  </svg>
  <span>Campus Connect</span>
</span>
