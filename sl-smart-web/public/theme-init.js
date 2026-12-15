// Aplica o tema salvo antes da renderização para evitar flash de tema incorreto.
// Arquivo externo (e não inline) para permitir Content-Security-Policy com script-src 'self'.
;(function () {
  try {
    var raw = localStorage.getItem('slsmart-ui')
    var theme = raw ? JSON.parse(raw).state.theme : 'system'
    var dark = theme === 'dark' || (theme !== 'light' && window.matchMedia('(prefers-color-scheme: dark)').matches)
    if (dark) document.documentElement.classList.add('dark')
  } catch (_) {
    /* preferência inválida: mantém o tema claro */
  }
})()
