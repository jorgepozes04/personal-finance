import { expect, test, type Page } from '@playwright/test'
import { flowDates } from './dates.ts'

const pad = (value: number) => String(value).padStart(2, '0')
const now = new Date()
const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
const { purchasedOn, months } = flowDates(today)
const [previousMonth, thisMonth, nextMonth] = months

// yyyy-MM-dd as the app shows and reads it.
const brazilian = (date: string) => date.split('-').reverse().join('/')

const monthName = (month: string) =>
  new Intl.DateTimeFormat('pt-BR', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(
    new Date(`${month}-01T00:00:00Z`),
  )

// Exact, or the calendar button of a date field would match its label too.
const textbox = (page: Page, name: string) => page.getByRole('textbox', { name, exact: true })

const select = (page: Page, name: string, label: string) =>
  page.getByRole('combobox', { name, exact: true }).selectOption({ label })

const openSection = (page: Page, name: string) =>
  page.getByRole('navigation', { name: 'Principal' }).getByRole('link', { name }).click()

const save = (page: Page) => page.getByRole('button', { name: 'Salvar' }).click()

async function expectTile(page: Page, title: string, planned: string, realized: string) {
  const tile = page.getByRole('region', { name: title, exact: true })
  await expect(tile.getByRole('term')).toHaveText(['Realizado', 'Previsto'])
  await expect(tile.getByRole('definition')).toHaveText([realized, planned])
}

test('a month of personal finance, from registration to the summary', async ({ page }) => {
  const name = 'Pessoa de Teste'
  const email = `e2e-${Date.now()}-${Math.random().toString(36).slice(2, 8)}@example.com`

  await test.step('register', async () => {
    await page.goto('/cadastro')
    await textbox(page, 'Nome').fill(name)
    await textbox(page, 'E-mail').fill(email)
    await page.getByLabel('Senha').fill('senha-de-teste')
    await page.getByRole('button', { name: 'Criar conta' }).click()
    await expect(page.getByRole('heading', { name: `Olá, ${name}` })).toBeVisible()
  })

  await test.step('add the salary, already received', async () => {
    await openSection(page, 'Lançamentos')
    await page.getByRole('link', { name: 'Novo lançamento' }).click()
    await select(page, 'Tipo', 'Entrada')
    await textbox(page, 'Descrição').fill('Salário')
    await textbox(page, 'Valor').pressSequentially('500000')
    await expect(textbox(page, 'Valor')).toHaveValue('5.000,00')
    await expect(textbox(page, 'Vencimento')).toHaveValue(brazilian(today))
    await select(page, 'Categoria', 'Salário')
    await page.getByRole('checkbox', { name: 'Já foi recebido' }).check()
    await save(page)
    await expect(page.getByRole('listitem').filter({ hasText: 'Salário' })).toContainText(
      `Recebido em ${brazilian(today)}`,
    )
  })

  await test.step('add the rent as a fixed entry and pay this month', async () => {
    await openSection(page, 'Fixos')
    await page.getByRole('link', { name: 'Novo fixo' }).click()
    await textbox(page, 'Descrição').fill('Aluguel')
    await textbox(page, 'Valor').pressSequentially('150000')
    await textbox(page, 'Vencimento').fill(brazilian(`${thisMonth}-10`))
    await select(page, 'Categoria', 'Moradia')
    // From the first day, so this month has its occurrence even after the 10th.
    await textbox(page, 'Início').fill(brazilian(`${thisMonth}-01`))
    await save(page)
    await expect(page.getByRole('listitem').filter({ hasText: 'Aluguel' })).toContainText('Todo dia 10')

    await openSection(page, 'Lançamentos')
    await page.getByRole('button', { name: 'Marcar como pago Aluguel' }).click()
    await page.getByRole('form', { name: 'Marcar como pago Aluguel' }).getByRole('button', { name: 'Confirmar' }).click()
    await expect(page.getByRole('listitem').filter({ hasText: 'Aluguel' })).toContainText(
      `Pago em ${brazilian(today)}`,
    )
  })

  await test.step('add a card', async () => {
    await openSection(page, 'Cartões')
    await page.getByRole('link', { name: 'Novo cartão' }).click()
    await textbox(page, 'Nome').fill('Visa')
    await textbox(page, 'Limite').pressSequentially('500000')
    await textbox(page, 'Dia do fechamento').fill('2')
    await textbox(page, 'Dia do vencimento').fill('10')
    await save(page)
    await expect(page.getByRole('link', { name: 'Visa', exact: true })).toBeVisible()
  })

  await test.step('buy in three installments', async () => {
    await page.getByRole('link', { name: 'Visa', exact: true }).click()
    await page.getByRole('link', { name: 'Nova compra' }).click()
    await textbox(page, 'Descrição').fill('Geladeira')
    await textbox(page, 'Valor total').pressSequentially('60000')
    await select(page, 'Parcelas', '3')
    await textbox(page, 'Data da compra').fill(brazilian(purchasedOn))
    await select(page, 'Categoria', 'Outras despesas')
    await save(page)
    await expect(page.getByRole('heading', { name: 'Visa', level: 1 })).toBeVisible()
  })

  await test.step('pay the first invoice', async () => {
    await page.getByRole('link', { name: `Fatura de ${monthName(previousMonth)}` }).click()
    await expect(page.getByTestId('invoice-total')).toHaveText('R$ 200,00')
    await page.getByRole('button', { name: 'Pagar fatura' }).click()
    const payment = page.getByRole('form', { name: 'Pagar fatura' })
    await payment.getByRole('textbox', { name: 'Data do pagamento', exact: true }).fill(brazilian(today))
    await payment.getByRole('button', { name: 'Confirmar' }).click()
    await expect(page.getByText(`Paga em ${brazilian(today)}`)).toBeVisible()
  })

  await test.step('each of the three months has its installment', async () => {
    for (const month of months) {
      await page.goto(`/lancamentos?mes=${month}`)
      const invoices = page.getByRole('region', { name: 'Faturas' })
      await expect(invoices.getByRole('listitem').filter({ hasText: 'Visa' })).toContainText('R$ 200,00')
    }
  })

  await test.step('paying the invoice created no transaction', async () => {
    await page.goto(`/lancamentos?mes=${previousMonth}`)
    await expect(page.getByText('Nenhum lançamento neste mês.')).toBeVisible()
  })

  await test.step('the summary of each month', async () => {
    await page.goto(`/?mes=${previousMonth}`)
    await expectTile(page, 'Saídas', 'R$ 200,00', 'R$ 200,00')

    await page.goto(`/?mes=${thisMonth}`)
    await expectTile(page, 'Saídas', 'R$ 1.700,00', 'R$ 1.500,00')
    await expectTile(page, 'Entradas', 'R$ 5.000,00', 'R$ 5.000,00')

    await page.goto(`/?mes=${nextMonth}`)
    await expectTile(page, 'Saídas', 'R$ 1.700,00', 'R$ 0,00')
  })
})

test('security headers', async ({ request }) => {
  const page = await request.get('/')
  expect(page.headers()['content-security-policy']).toContain("frame-ancestors 'none'")
  expect(page.headers()['x-content-type-options']).toBe('nosniff')
  // Absent or bare: the version would tell an attacker which flaws to try.
  expect(page.headers()['server'] ?? 'nginx').toBe('nginx')

  // Only the health check is proxied, so the rest of the actuator is just another SPA route.
  const info = await request.get('/actuator/info')
  expect(info.headers()['content-type']).toContain('text/html')
  expect(await info.text()).toContain('<div id="root"></div>')
})
