import * as React from 'react'

/** Assina um media query. No servidor e sem `matchMedia`, devolve false. */
export function useMediaQuery(query: string): boolean {
  return React.useSyncExternalStore(
    (onChange) => {
      if (typeof window.matchMedia !== 'function') return () => {}
      const media = window.matchMedia(query)
      media.addEventListener('change', onChange)
      return () => media.removeEventListener('change', onChange)
    },
    () => (typeof window.matchMedia === 'function' ? window.matchMedia(query).matches : false),
    () => false,
  )
}

/**
 * Verdadeiro quando o elemento observado tem pelo menos `minPx` de largura.
 * Serve para decidir layout pela área útil, não pela janela.
 */
export function useMinWidth(minPx: number) {
  const ref = React.useRef<HTMLDivElement>(null)
  const [matches, setMatches] = React.useState(false)

  React.useLayoutEffect(() => {
    const element = ref.current
    if (!element) return
    const update = (width: number) => setMatches(width >= minPx)
    update(element.getBoundingClientRect().width)
    if (typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver((entries) => {
      update(entries[0]?.contentRect.width ?? 0)
    })
    observer.observe(element)
    return () => observer.disconnect()
  }, [minPx])

  return [ref, matches] as const
}
