/**
 * Valida um destino de redirecionamento vindo de entrada externa (query string, estado salvo).
 * Aceita somente caminhos internos absolutos. Bloqueia URLs com esquema, URLs relativas ao
 * protocolo (`//host`) e barras invertidas, que navegadores normalizam para `/` — vetor de
 * open redirect conhecido no React Router v6 (GHSA-wrjc-x8rr-h8h6).
 *
 * Toda navegação para destinos não confiáveis DEVE passar por esta função.
 */
export function safeInternalPath(candidate: string | null | undefined, fallback = '/'): string {
  if (!candidate) return fallback

  let value: string
  try {
    value = decodeURIComponent(candidate).trim()
  } catch {
    return fallback
  }

  const hasControlChars = [...value].some((char) => {
    const code = char.charCodeAt(0)
    return code < 0x20 || code === 0x7f
  })
  if (hasControlChars) return fallback
  if (!value.startsWith('/') || value.startsWith('//')) return fallback
  if (value.includes('\\')) return fallback
  if (/^\/[^/]*:/.test(value)) return fallback

  return value
}
