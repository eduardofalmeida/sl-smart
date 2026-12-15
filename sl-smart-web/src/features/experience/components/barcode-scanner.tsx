import * as React from 'react'
import { useTranslation } from 'react-i18next'
import { Button } from '@/components/ui/button'

interface BarcodeScannerProps {
  onDetected: (code: string) => void
  onClose: () => void
}

export function BarcodeScanner({ onDetected, onClose }: BarcodeScannerProps) {
  const { t } = useTranslation()
  const hostRef = React.useRef<HTMLDivElement>(null)
  const [error, setError] = React.useState<string>()

  React.useEffect(() => {
    let scanner: { stop: () => Promise<void>; clear: () => void | Promise<void> } | undefined
    let cancelled = false
    async function start() {
      try {
        const { Html5Qrcode } = await import('html5-qrcode')
        if (cancelled || !hostRef.current) return
        const instance = new Html5Qrcode(hostRef.current.id)
        scanner = instance
        await instance.start(
          { facingMode: 'environment' },
          { fps: 8, qrbox: { width: 240, height: 240 } },
          (decoded) => {
            onDetected(decoded)
            void instance.stop()
          },
          () => undefined,
        )
      } catch {
        if (!cancelled) setError(t('experience.scannerError'))
      }
    }
    void start()
    return () => {
      cancelled = true
      void scanner?.stop().catch(() => undefined)
      try {
        void scanner?.clear()
      } catch {
        /* ignore */
      }
    }
  }, [onDetected, t])

  return (
    <div className="grid gap-3">
      <div id="sl-smart-scanner" ref={hostRef} className="min-h-56 overflow-hidden rounded-lg bg-black" />
      {error ? <p className="text-sm text-destructive">{error}</p> : null}
      <Button type="button" variant="outline" onClick={onClose}>{t('common.close')}</Button>
    </div>
  )
}
