/// <reference types="vitest/config" />
import { fileURLToPath } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

const repoRoot = fileURLToPath(new URL('..', import.meta.url))

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  // Read the repository-root .env, which docker compose also uses, so API_PORT is set
  // in one place. The '' prefix loads every variable (not only VITE_* ones). They are
  // used only here in the config and are never sent to the browser.
  const env = loadEnv(mode, repoRoot, '')
  const apiTarget = `http://localhost:${env.API_PORT || 8080}`

  return {
    plugins: [react(), tailwindcss()],
    server: {
      // In development the browser only talks to Vite (port 5173). Vite forwards /api
      // calls to the Spring Boot backend, so the app is "same origin" just like in
      // production behind CloudFront, and no CORS setup is needed.
      proxy: {
        '/api': apiTarget,
      },
    },
    test: {
      environment: 'jsdom',
      setupFiles: ['./src/test/setup.ts'],
    },
  }
})
