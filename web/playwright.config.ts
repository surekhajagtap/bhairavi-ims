import { defineConfig } from '@playwright/test';

/**
 * End-to-end test of the main flow (TRD section 9) on a throwaway stack: its own database and API (port 18080) and the
 * web app (port 5174). Uses the Chrome installed on the computer. Run: pnpm e2e
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 180_000,
  expect: { timeout: 20_000 },
  workers: 1,
  reporter: [['list']],
  globalTeardown: './e2e/teardown.ts',
  use: {
    baseURL: 'http://localhost:5174',
    channel: 'chrome',
    headless: true,
    trace: 'off',
    acceptDownloads: true,
  },
  webServer: [
    {
      command: 'bash e2e/start-api.sh',
      url: 'http://localhost:18080/api/health',
      timeout: 180_000,
      reuseExistingServer: false,
      stdout: 'ignore',
      stderr: 'pipe',
    },
    {
      command: 'pnpm exec vite --port 5174 --strictPort',
      env: { API_URL: 'http://localhost:18080' },
      url: 'http://localhost:5174',
      timeout: 60_000,
      reuseExistingServer: false,
    },
  ],
});
