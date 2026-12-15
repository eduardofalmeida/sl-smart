import type * as React from 'react'
import { QueryClientProvider, type QueryClient } from '@tanstack/react-query'
import { domAnimation, LazyMotion, MotionConfig } from 'framer-motion'
import { I18nextProvider } from 'react-i18next'
import { Toaster } from 'sonner'
import { ThemeSync } from '@/components/theme/theme-sync'
import { TooltipProvider } from '@/components/ui/tooltip'
import i18n from '@/i18n'
import { useUiStore } from '@/stores/ui-store'

function ThemedToaster() {
  const theme = useUiStore((state) => state.theme)
  return <Toaster theme={theme} position="top-right" richColors closeButton />
}

export function AppProviders({ queryClient, children }: { queryClient: QueryClient; children: React.ReactNode }) {
  return (
    <I18nextProvider i18n={i18n}>
      <QueryClientProvider client={queryClient}>
        <LazyMotion features={domAnimation} strict>
          <MotionConfig reducedMotion="user">
            <TooltipProvider delayDuration={400}>
              <ThemeSync />
              {children}
              <ThemedToaster />
            </TooltipProvider>
          </MotionConfig>
        </LazyMotion>
      </QueryClientProvider>
    </I18nextProvider>
  )
}
