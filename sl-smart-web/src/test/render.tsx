import type * as React from 'react'
import { QueryClient } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { createMemoryRouter, RouterProvider, type RouteObject } from 'react-router-dom'
import { AppProviders } from '@/app/app-providers'

export function createTestQueryClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } },
  })
}

export function renderWithProviders(ui: React.ReactNode, queryClient = createTestQueryClient()) {
  return render(<AppProviders queryClient={queryClient}>{ui}</AppProviders>)
}

export function renderRoutes(routes: RouteObject[], initialPath = '/') {
  const router = createMemoryRouter(routes, { initialEntries: [initialPath] })
  const result = renderWithProviders(<RouterProvider router={router} />)
  return { ...result, router }
}
