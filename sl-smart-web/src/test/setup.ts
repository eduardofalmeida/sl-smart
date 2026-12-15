import '@testing-library/jest-dom/vitest'
import { cleanup, configure } from '@testing-library/react'
import { afterEach, vi } from 'vitest'

vi.mock('@stomp/stompjs', () => ({
  Client: class {
    activate() {}
    deactivate() { return Promise.resolve() }
    subscribe() { return { unsubscribe() {} } }
  },
}))

configure({ asyncUtilTimeout: 10_000 })
import '@/i18n'
import { useSessionStore } from '@/stores/session-store'

// APIs de navegador ausentes no jsdom, usadas por Radix UI e pelo ThemeSync.
if (!window.matchMedia) {
  Object.defineProperty(window, 'matchMedia', {
    writable: true,
    value: (query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addEventListener: () => {},
      removeEventListener: () => {},
      addListener: () => {},
      removeListener: () => {},
      dispatchEvent: () => false,
    }),
  })
}

class ResizeObserverStub {
  observe() {}
  unobserve() {}
  disconnect() {}
}
globalThis.ResizeObserver ??= ResizeObserverStub as unknown as typeof ResizeObserver

Element.prototype.scrollIntoView ??= function scrollIntoView() {}
Element.prototype.hasPointerCapture ??= () => false
Element.prototype.releasePointerCapture ??= () => {}

afterEach(() => {
  cleanup()
  localStorage.clear()
  useSessionStore.setState({ accessToken: null, hasSession: false, activeStoreId: null })
})
