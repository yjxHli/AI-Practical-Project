import { defineConfig, devices } from '@playwright/test'

/**
 * 仓库根级 Playwright 配置：用例位于 e2e/，从仓库根执行 `npm run e2e`。
 * 浏览器复用本机 Chrome（channel: chrome），无需下载 Playwright 自带 Chromium。
 * 用例默认全部跳过（以 E2E_ENABLED=1 控制），避免误跑未就绪环境。
 */
export default defineConfig({
  testDir: 'e2e',
  fullyParallel: false,
  // 仅重试失败用例；首次失败必须保留在报告中，禁止把重试通过当成首次通过。
  retries: Number(process.env.E2E_RETRIES ?? (process.env.CI ? 1 : 0)),
  timeout: 60_000,
  expect: { timeout: 10_000 },
  globalSetup: './e2e/support/global-setup.ts',
  globalTeardown: './e2e/support/global-teardown.ts',
  outputDir: process.env.E2E_OUTPUT_DIR ?? 'test-results',
  reporter: [['list'], ['html', { outputFolder: 'playwright-report', open: 'never' }]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure'
  },
  projects: [{ name: 'chrome', use: { ...devices['Desktop Chrome'], channel: 'chrome' } }]
})
