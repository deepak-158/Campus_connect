const paths = {
  admin: 'M12 3l8 3v6c0 5-4 8-8 9-4-1-8-4-8-9V6z',
  home: 'M3 11 12 3l9 8M5 10v10h14V10', errands: 'M3 7l9-4 9 4v10l-9 4-9-4zM3 7l9 4 9-4M12 11v10', items: 'M4 9h16l-1 11H5zM8 9a4 4 0 0 1 8 0',
  sell: 'M12 5v14M5 12h14', orders: 'M7 3h10v18l-5-3-5 3zM10 8h4M10 12h4', chat: 'M4 5h16v11H9l-5 4z',
  notes: 'M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 21h4', profile: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8M4 21c1-5 15-5 16 0' }
export const Icon = ({ name }) => <svg className="icon" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d={paths[name]} /></svg>
