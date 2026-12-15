/** Telas de balcão, salão, cozinha e delivery: usam a área toda e dispensam a barra inferior. */
export function isOperationalPath(pathname: string): boolean {
  return (
    pathname === '/pdv' ||
    pathname === '/cozinha' ||
    pathname === '/delivery' ||
    pathname.startsWith('/comandas')
  )
}
