export const LOGIN_PATH = '/login'
export const CHANGE_PASSWORD_PATH = '/change-password'

type LocationLike = { pathname: string; search: string }

/** Destino interno preservado em `?redirect=` (validado com safeInternalPath ao ser lido). */
export function withRedirect(path: string, target: string): string {
  return target === '/' ? path : `${path}?redirect=${encodeURIComponent(target)}`
}

export function loginPathFor(location: LocationLike): string {
  return withRedirect(LOGIN_PATH, `${location.pathname}${location.search}`)
}

export function changePasswordPathFor(location: LocationLike): string {
  return withRedirect(CHANGE_PASSWORD_PATH, `${location.pathname}${location.search}`)
}
