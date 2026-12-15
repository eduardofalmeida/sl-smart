export function registerPwa(): void {
  if (import.meta.env.MODE === 'test' || typeof navigator === 'undefined' || !('serviceWorker' in navigator)) {
    return
  }
  if (import.meta.env.DEV) {
    return
  }
  void navigator.serviceWorker.register('/sw.js').catch(() => undefined)
}
