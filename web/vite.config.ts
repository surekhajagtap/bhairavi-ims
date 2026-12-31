/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// The dev server proxies /api to the backend, so the refresh-token cookie stays same-origin.
const apiTarget = process.env.API_URL ?? 'http://localhost:8080';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': { target: apiTarget, changeOrigin: false },
    },
  },
  build: {
    sourcemap: false, // the live site must not hand out its source code
    // MUI + DataGrid are large; feature screens are already split per route. Office desktops on LAN/broadband.
    chunkSizeWarningLimit: 1000,
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    include: ['src/**/*.test.{ts,tsx}'], // e2e/ is Playwright (pnpm e2e)
    css: false,
    testTimeout: 30000, // long form-filling flows on a busy machine
    maxWorkers: 4, // screens lazy-load MUI + DataGrid; too many parallel jsdom workers starve each other
  },
});
