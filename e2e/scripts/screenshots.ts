// Takes the README screenshots from a running app with DEMO_DATA=true: npm run screenshots.
// E2E_BASE_URL and E2E_CHANNEL work as in playwright.config.ts.
import { chromium, expect, type Browser, type Page } from '@playwright/test'
import { join } from 'node:path'

const BASE_URL = process.env.E2E_BASE_URL ?? 'http://127.0.0.1:8000'
const TIME_ZONE = 'America/Sao_Paulo'
const OUTPUT = join(import.meta.dirname, '../../docs/screenshots')

async function signIn(browser: Browser, width: number, height: number) {
  const context = await browser.newContext({
    baseURL: BASE_URL,
    viewport: { width, height },
    timezoneId: TIME_ZONE,
    locale: 'pt-BR',
    reducedMotion: 'reduce',
  })
  const page = await context.newPage()
  await page.goto('/entrar')
  await page.getByRole('textbox', { name: 'E-mail' }).fill('demo@example.com')
  await page.getByLabel('Senha').fill('demonstracao')
  await page.getByRole('button', { name: 'Entrar' }).click()
  await expect(page.getByRole('heading', { name: 'Olá, Conta de demonstração' })).toBeVisible()
  return page
}

// Saves what is on screen once nothing says it is loading and there is no error. The caller first waits for something
// of the new page: after a client-side navigation, the old page may still be there.
async function save(page: Page, name: string, { fullPage = false } = {}) {
  await expect(page.getByText('Carregando')).toHaveCount(0)
  await expect(page.getByRole('alert')).toHaveCount(0)
  await page.evaluate('document.fonts.ready')
  // Out of the way, so that no link shows as hovered.
  await page.mouse.move(0, 0)
  // The chart animates its bars in after the data arrives.
  await page.waitForTimeout(2000)
  await page.screenshot({ path: join(OUTPUT, `${name}.png`), fullPage })
  console.log(`${name}.png`)
}

async function open(page: Page, section: string, heading: string) {
  await page.getByRole('navigation', { name: 'Principal' }).getByRole('link', { name: section }).click()
  await expect(page.getByRole('heading', { name: heading, level: 1 })).toBeVisible()
}

const browser = await chromium.launch({ channel: process.env.E2E_CHANNEL })
try {
  const desktop = await signIn(browser, 1280, 900)
  await save(desktop, 'inicio', { fullPage: true })

  await open(desktop, 'Lançamentos', 'Lançamentos')
  await save(desktop, 'lancamentos')

  await open(desktop, 'Fixos', 'Fixos')
  await save(desktop, 'fixos')

  await open(desktop, 'Cartões', 'Cartões')
  await desktop.getByRole('link', { name: 'Cartão Roxo', exact: true }).click()
  await expect(desktop.getByRole('heading', { name: 'Cartão Roxo', level: 1 })).toBeVisible()
  await save(desktop, 'cartao')

  // A closed invoice has all its purchases and the button to pay it; otherwise, the first unpaid one.
  const invoices = desktop.getByRole('listitem').filter({ has: desktop.getByRole('link', { name: /^Fatura de/ }) })
  const closed = invoices.filter({ hasText: 'Fechada' })
  const invoice = (await closed.count()) > 0 ? closed.first() : invoices.first()
  await invoice.getByRole('link').click()
  await expect(desktop.getByTestId('invoice-total')).toBeVisible()
  await save(desktop, 'fatura')

  const phone = await signIn(browser, 390, 844)
  await save(phone, 'inicio-celular')
} finally {
  await browser.close()
}
