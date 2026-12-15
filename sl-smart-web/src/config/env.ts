const apiOrigin = (import.meta.env.VITE_API_URL ?? '').replace(/\/+$/, '')

export const env = {
  /** Base das rotas versionadas da API. Vazio = mesma origem (proxy do Vite em dev, Nginx em produção). */
  apiBaseUrl: `${apiOrigin}/api/v1`,
  appName: 'SL Smart',
  isDev: import.meta.env.DEV,
} as const
