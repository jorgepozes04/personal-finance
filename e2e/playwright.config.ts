import { defineConfig, devices } from '@playwright/test'

// The API's time zone. The test and the browser must agree with it on which day is today, or in
// the evening a UTC machine would send tomorrow as a payment date and be refused.
const TIME_ZONE = 'America/Sao_Paulo'
process.env.TZ = TIME_ZONE

export default defineConfig({
  testDir: '.',
  testMatch: '*.spec.ts',
  workers: 1,
  // One long flow, against a JVM that may still be cold.
  timeout: 90_000,
  forbidOnly: !!process.env.CI,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://127.0.0.1:8000',
    timezoneId: TIME_ZONE,
    locale: 'pt-BR',
    trace: 'retain-on-failure',
  },
  projects: [
    {
      name: 'chromium',
      // E2E_CHANNEL runs an installed browser (msedge, chrome) instead of the bundled Chromium.
      use: { ...devices['Desktop Chrome'], channel: process.env.E2E_CHANNEL },
    },
  ],
})
