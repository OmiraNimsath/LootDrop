/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    // In development the browser only talks to Vite (port 5173). Vite forwards /api
    // calls to the Spring Boot backend, so the app is "same origin" just like in
    // production behind CloudFront, and no CORS setup is needed.
    // Set API_PROXY_TARGET if the backend is not on port 8080.
    proxy: {
      '/api': process.env.API_PROXY_TARGET ?? 'http://localhost:8080',
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
  },
})
