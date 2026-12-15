/// <reference types="vitest/config" />
import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const apiProxyTarget = env.VITE_DEV_API_PROXY_TARGET || 'http://localhost:8080'

  return {
    plugins: [react(), tailwindcss()],
    resolve: {
      alias: { '@': path.resolve(import.meta.dirname, 'src') },
    },
    server: {
      port: 5173,
      strictPort: true,
      proxy: {
        '/api': { target: apiProxyTarget, changeOrigin: true },
        '/ws': { target: apiProxyTarget, changeOrigin: true, ws: true },
      },
    },
    build: {
      sourcemap: 'hidden',
      target: 'es2022',
      rolldownOptions: {
        output: {
          // Vendors em chunks estáveis: deploys da aplicação não invalidam o cache das bibliotecas.
          codeSplitting: {
            groups: [
              { name: 'vendor-react', test: /node_modules[\\/](react|react-dom|scheduler|react-router|react-router-dom|@remix-run)[\\/]/ },
              { name: 'vendor-ui', test: /node_modules[\\/](@radix-ui|radix-ui|@floating-ui|framer-motion|motion-dom|motion-utils|sonner|lucide-react)[\\/]/ },
              { name: 'vendor-data', test: /node_modules[\\/](@tanstack|axios|zustand|i18next|react-i18next|date-fns|@stomp)[\\/]/ },
            ],
          },
        },
      },
    },
    test: {
      environment: 'jsdom',
      globals: true,
      setupFiles: ['./src/test/setup.ts'],
      css: false,
      restoreMocks: true,
      testTimeout: 15_000,
      coverage: {
        provider: 'v8',
        include: ['src/**/*.{ts,tsx}'],
        exclude: ['src/test/**', 'src/main.tsx', 'src/**/*.d.ts'],
      },
    },
  }
})
