const CHANNEL = 'sl-smart-storefront-status'

/** Avisa outras abas da mesma origem para relerem o cardápio público. */
export function publishStorefrontStatus(slug: string) {
  if (!slug || typeof BroadcastChannel === 'undefined') return
  const channel = new BroadcastChannel(CHANNEL)
  channel.postMessage({ slug })
  channel.close()
}

export function subscribeStorefrontStatus(slug: string, onChange: () => void) {
  if (!slug || typeof BroadcastChannel === 'undefined') return () => {}
  const channel = new BroadcastChannel(CHANNEL)
  channel.onmessage = (event: MessageEvent<{ slug?: string }>) => {
    if (event.data?.slug === slug) onChange()
  }
  return () => channel.close()
}
