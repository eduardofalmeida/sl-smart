import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { RouterProvider } from 'react-router-dom'
import { AppProviders } from '@/app/app-providers'
import { createAppRouter } from '@/app/router'
import { createQueryClient } from '@/lib/query-client'
import { registerPwa } from '@/features/offline/pwa'
import '@/styles/globals.css'

registerPwa()

const rootElement = document.getElementById('root')
if (!rootElement) {
  throw new Error('Elemento #root não encontrado')
}

const queryClient = createQueryClient()
const router = createAppRouter()

createRoot(rootElement).render(
  <StrictMode>
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} future={{ v7_startTransition: true }} />
    </AppProviders>
  </StrictMode>,
)
