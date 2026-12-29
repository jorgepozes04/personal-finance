import { screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Card } from '../../api/cards'
import type { Category } from '../../api/categories'
import type { Purchase } from '../../api/purchases'
import {
  bodiesOf,
  countOf,
  deferred,
  json,
  networkFailure,
  status,
  queryClient,
  renderLoggedIn,
  routes,
  type UserEvents,
  STALE_MESSAGE,
  staleVersion,
} from '../../test/renderApp'

const visa: Card = {
  id: 'k1',
  name: 'Visa',
  limit: '5000.00',
  availableLimit: '4400.00',
  closingDay: 25,
  dueDay: 5,
  archived: false,
  version: 0,
}
const master: Card = { ...visa, id: 'k2', name: 'Master', closingDay: 3, dueDay: 10 }
const old: Card = { ...visa, id: 'k3', name: 'Antigo', archived: true }

const salary: Category = { id: 'c1', name: 'Salário', type: 'INCOME', color: '#16a34a', archived: false, version: 0 }
const food: Category = { id: 'c3', name: 'Mercado', type: 'EXPENSE', color: '#f97316', archived: false, version: 0 }
const gifts: Category = { id: 'c4', name: 'Presentes', type: 'EXPENSE', color: '#db2777', archived: true, version: 0 }

const tv: Purchase = {
  id: 'p1',
  cardId: 'k1',
  description: 'TV',
  amount: '300.00',
  installmentCount: 3,
  purchasedOn: '2026-12-10',
  category: food,
  locked: false,
  installments: [
    { number: 1, amount: '100.00', invoiceId: 'i1', dueMonth: '2027-01' },
    { number: 2, amount: '100.00', invoiceId: 'i2', dueMonth: '2027-02' },
    { number: 3, amount: '100.00', invoiceId: 'i3', dueMonth: '2027-03' },
  ],
  version: 1,
}

const CARDS = 'GET /api/cards'
const CATEGORIES = 'GET /api/categories'
const CREATE = 'POST /api/purchases'
const ONE = 'GET /api/purchases/p1'
const SAVE = 'PUT /api/purchases/p1'
const DELETE = 'DELETE /api/purchases/p1'

const PAID_DETAIL = 'A compra cairia numa fatura já paga. Desfaça o pagamento dela antes.'
const LOCKED_DETAIL = 'Esta compra está numa fatura paga. Desfaça o pagamento antes de alterá-la.'
const LOCKED_NOTICE = 'Esta compra está numa fatura paga. Desfaça o pagamento para alterá-la.'

const location = () => screen.getByTestId('location').textContent
const field = (label: string) => screen.getByLabelText<HTMLInputElement>(label)
const described = (label: string) => {
  const element = field(label)
  return (element.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent ?? '')
    .join(' ')
    .replaceAll('\u00a0', ' ')
}
const optionsOf = (label: string) =>
  within(screen.getByLabelText(label)).getAllByRole('option').map((option) => option.textContent)

function serves(cards: Card[] = [visa, master, old], categories: Category[] = [salary, food, gifts]) {
  routes[CARDS] = () => Response.json(cards)
  routes[CATEGORIES] = () => Response.json(categories)
}

async function openNew(url = '/compras/nova?cartao=k1', cards?: Card[], categories?: Category[]) {
  serves(cards, categories)
  const user = await renderLoggedIn(url)
  await screen.findByRole('heading', { name: 'Nova compra' })
  await waitFor(() => expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled())
  return user
}

async function openEdit(purchase: Purchase = tv) {
  serves()
  routes[ONE] = () => Response.json(purchase)
  const user = await renderLoggedIn('/compras/p1')
  await screen.findByRole('heading', { name: 'Editar compra' })
  await screen.findByLabelText('Descrição')
  return user
}

async function fill(user: UserEvents, text: string, amount: string) {
  await user.type(field('Descrição'), text)
  await user.type(field('Valor total'), amount)
  await user.selectOptions(field('Categoria'), 'Mercado')
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 17, 12))
})

afterEach(() => {
  vi.useRealTimers()
})

describe('purchase form fields', () => {
  it('has the card from the URL chosen, active cards only, installments from 1 to 24 and today', async () => {
    await openNew()

    expect(optionsOf('Cartão')).toEqual(['Escolha um cartão', 'Visa', 'Master'])
    expect(field('Cartão')).toHaveValue('k1')
    expect(field('Descrição')).toHaveValue('')
    expect(field('Valor total')).toHaveValue('')
    expect(optionsOf('Parcelas')).toEqual(Array.from({ length: 24 }, (_, index) => String(index + 1)))
    expect(field('Parcelas')).toHaveValue('1')
    expect(field('Data da compra')).toHaveValue('17/12/2026')
    expect(optionsOf('Categoria')).toEqual(['Escolha uma categoria', 'Mercado'])
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
  })

  it('has no card chosen without one in the URL, or with an unknown or archived one', async () => {
    await openNew('/compras/nova')
    expect(field('Cartão')).toHaveValue('')
  })

  it('ignores an archived card in the URL', async () => {
    await openNew('/compras/nova?cartao=k3')
    expect(field('Cartão')).toHaveValue('')
  })

  it('points to the card form when there is no active card', async () => {
    serves([old])
    await renderLoggedIn('/compras/nova')

    expect(await screen.findByText(/Não há cartão ativo/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Cadastrar cartão' })).toHaveAttribute('href', '/cartoes/novo')
  })

  it('offers to try again when the cards fail to load', async () => {
    serves()
    routes[CARDS] = networkFailure
    const user = await renderLoggedIn('/compras/nova')

    expect(await screen.findByText('Não foi possível carregar os cartões.')).toBeInTheDocument()
    serves()
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByRole('heading', { name: 'Nova compra' })).toBeInTheDocument()
  })
})

describe('purchase form hints', () => {
  it('follows the amount and the installments', async () => {
    const user = await openNew()
    expect(described('Parcelas')).toBe('')

    await user.type(field('Valor total'), '60000')
    await user.selectOptions(field('Parcelas'), '3')
    expect(described('Parcelas')).toBe('3x de R$ 200,00')

    await user.clear(field('Valor total'))
    await user.type(field('Valor total'), '10000')
    expect(described('Parcelas')).toBe('33,34 na primeira e 33,33 nas demais')

    await user.selectOptions(field('Parcelas'), '1')
    expect(described('Parcelas')).toBe('')
  })

  it('says which invoice receives the first installment, by the card and the date', async () => {
    const user = await openNew()
    expect(described('Data da compra')).toBe(
      'Primeira parcela na fatura de janeiro de 2027, que vence 05/01/2027.',
    )

    await user.clear(field('Data da compra'))
    await user.type(field('Data da compra'), '25/12/2026')
    expect(described('Data da compra')).toBe(
      'Primeira parcela na fatura de fevereiro de 2027, que vence 05/02/2027.',
    )

    await user.selectOptions(field('Cartão'), 'Master')
    expect(described('Data da compra')).toBe(
      'Primeira parcela na fatura de janeiro de 2027, que vence 10/01/2027.',
    )
  })

  it('has no invoice hint without a card or with an incomplete date', async () => {
    const user = await openNew('/compras/nova')
    expect(described('Data da compra')).toBe('')

    await user.selectOptions(field('Cartão'), 'Visa')
    await user.clear(field('Data da compra'))
    await user.type(field('Data da compra'), '25/12')

    expect(described('Data da compra')).toBe('')
  })
})

describe('creating a purchase', () => {
  it('sends the amount as a string and returns to the card page', async () => {
    routes[CREATE] = () => Response.json(tv, { status: 201 })
    routes['GET /api/cards/k1'] = () => Response.json(visa)
    routes['GET /api/cards/k1/invoices'] = () => Response.json([])
    const user = await openNew()
    await fill(user, 'Sofá', '1.234,56')
    await user.selectOptions(field('Parcelas'), '12')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(location()).toBe('/cartoes/k1'))
    expect(bodiesOf(CREATE)).toEqual([
      {
        cardId: 'k1',
        description: 'Sofá',
        amount: '1234.56',
        installmentCount: 12,
        purchasedOn: '2026-12-17',
        categoryId: 'c3',
      },
    ])
  })

  it('returns to the page of the card chosen in the form', async () => {
    routes[CREATE] = () => Response.json(tv, { status: 201 })
    routes['GET /api/cards/k2'] = () => Response.json(master)
    routes['GET /api/cards/k2/invoices'] = () => Response.json([])
    const user = await openNew()
    await fill(user, 'Sofá', '100')
    await user.selectOptions(field('Cartão'), 'Master')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(location()).toBe('/cartoes/k2'))
    expect(bodiesOf(CREATE)).toMatchObject([{ cardId: 'k2' }])
  })

  it('refreshes the cards and the invoices after saving', async () => {
    routes[CREATE] = () => Response.json(tv, { status: 201 })
    routes['GET /api/cards/k1'] = () => Response.json(visa)
    routes['GET /api/cards/k1/invoices'] = () => Response.json([])
    const user = await openNew()
    await fill(user, 'Sofá', '100')
    const before = countOf(CARDS)
    // Not on screen, so they are only marked stale: another card, other months, an invoice and a purchase.
    const others = [['card', 'k9'], ['invoices', '2027-06'], ['invoice', 'i9'], ['purchase', 'p9']]
    others.forEach((queryKey) => queryClient.setQueryData(queryKey, {}))

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(location()).toBe('/cartoes/k1'))
    await waitFor(() => expect(countOf('GET /api/cards/k1/invoices')).toBeGreaterThan(0))
    expect(countOf(CARDS)).toBeGreaterThan(before)
    others.forEach((queryKey) =>
      expect(queryClient.getQueryState(queryKey)?.isInvalidated, queryKey.join(' ')).toBe(true),
    )
  })

  it('checks the card, the amount and the date before sending, focusing the first', async () => {
    const user = await openNew('/compras/nova')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(screen.getByText('Escolha um cartão.')).toBeInTheDocument()
    expect(screen.getByText('Informe um valor válido, como 1.234,56.')).toBeInTheDocument()
    expect(field('Cartão')).toHaveFocus()
    expect(bodiesOf(CREATE)).toEqual([])
  })

  it('checks an invalid date', async () => {
    const user = await openNew()
    await fill(user, 'Sofá', '100')
    await user.clear(field('Data da compra'))
    await user.type(field('Data da compra'), '31/02/2026')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(screen.getByText('Informe uma data válida.')).toBeInTheDocument()
    expect(field('Data da compra')).toHaveFocus()
  })

  it('refuses an installment below one cent before sending', async () => {
    const user = await openNew()
    await fill(user, 'Bala', '0,02')
    await user.selectOptions(field('Parcelas'), '3')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(screen.getByText('Cada parcela precisa ter pelo menos R$ 0,01.')).toBeInTheDocument()
    expect(field('Parcelas')).toHaveFocus()
    expect(bodiesOf(CREATE)).toEqual([])
  })

  it('shows the API field errors beside the fields and focuses the first', async () => {
    routes[CREATE] = json(400, {
      errors: { description: 'Informe uma descrição.', categoryId: 'Escolha uma categoria de saída.' },
    })
    const user = await openNew()
    await user.type(field('Valor total'), '100')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Informe uma descrição.')).toBeInTheDocument()
    expect(screen.getByText('Escolha uma categoria de saída.')).toBeInTheDocument()
    expect(field('Descrição')).toHaveFocus()
    expect(field('Descrição')).toHaveAccessibleDescription('Informe uma descrição.')
  })

  it('shows the detail of a 409 and keeps the form', async () => {
    routes[CREATE] = json(409, { detail: PAID_DETAIL })
    const user = await openNew()
    await fill(user, 'Sofá', '100')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(PAID_DETAIL)
    expect(location()).toBe('/compras/nova?cartao=k1')
    expect(field('Descrição')).toHaveValue('Sofá')
  })

  it('cannot be sent twice while saving', async () => {
    const pending = deferred()
    routes[CREATE] = () => pending.promise
    routes['GET /api/cards/k1'] = () => Response.json(visa)
    routes['GET /api/cards/k1/invoices'] = () => Response.json([])
    const user = await openNew()
    await fill(user, 'Sofá', '100')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(screen.getByRole('button', { name: 'Salvar' })).toBeDisabled()
    pending.resolve(Response.json(tv, { status: 201 }))
    await waitFor(() => expect(location()).toBe('/cartoes/k1'))
    expect(bodiesOf(CREATE)).toHaveLength(1)
  })
})

describe('editing a purchase', () => {
  it('keepsTheFormUsableWhenACategoryRefreshFails', async () => {
    await openEdit()
    routes[CATEGORIES] = status(502)

    await queryClient.refetchQueries({ queryKey: ['categories'] })
    await waitFor(() => expect(queryClient.getQueryState(['categories'])?.status).toBe('error'))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(screen.getByLabelText('Categoria')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled()
    expect(screen.queryByText('Não foi possível carregar as categorias.')).not.toBeInTheDocument()
  })

  it('fills the fields from the purchase', async () => {
    await openEdit()

    expect(field('Cartão')).toHaveValue('k1')
    expect(field('Descrição')).toHaveValue('TV')
    expect(field('Valor total')).toHaveValue('300,00')
    expect(field('Parcelas')).toHaveValue('3')
    expect(field('Data da compra')).toHaveValue('10/12/2026')
    expect(field('Categoria')).toHaveValue('c3')
    expect(described('Parcelas')).toBe('3x de R$ 100,00')
    expect(screen.getByRole('button', { name: 'Excluir' })).toBeInTheDocument()
  })

  it('keeps the category of the purchase even when archived', async () => {
    await openEdit({ ...tv, category: gifts })

    expect(optionsOf('Categoria')).toEqual(['Escolha uma categoria', 'Mercado', 'Presentes (arquivada)'])
    expect(field('Categoria')).toHaveValue('c4')
  })

  it('keeps the archived card of the purchase', async () => {
    await openEdit({ ...tv, cardId: 'k3' })

    expect(optionsOf('Cartão')).toContain('Antigo (arquivado)')
    expect(field('Cartão')).toHaveValue('k3')
  })

  it('saves the changes and returns to the card page', async () => {
    routes[SAVE] = () => Response.json(tv)
    routes['GET /api/cards/k1'] = () => Response.json(visa)
    routes['GET /api/cards/k1/invoices'] = () => Response.json([])
    const user = await openEdit()
    await user.clear(field('Descrição'))
    await user.type(field('Descrição'), 'Televisão')
    await user.selectOptions(field('Parcelas'), '2')

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(location()).toBe('/cartoes/k1'))
    expect(bodiesOf(SAVE)).toEqual([
      {
        cardId: 'k1',
        description: 'Televisão',
        amount: '300.00',
        installmentCount: 2,
        purchasedOn: '2026-12-10',
        categoryId: 'c3',
        version: 1,
      },
    ])
  })

  it('sends the version it loaded even after a background refresh brings a newer one', async () => {
    routes[SAVE] = () => Response.json(tv)
    const user = await openEdit()
    routes[ONE] = () => Response.json({ ...tv, description: 'TV nova', version: 2 })

    await queryClient.refetchQueries({ queryKey: ['purchase', 'p1'] })
    await waitFor(() => expect(queryClient.getQueryData<Purchase>(['purchase', 'p1'])?.version).toBe(2))
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(bodiesOf(SAVE)).toHaveLength(1))
    expect(bodiesOf(SAVE)[0]).toEqual({
      cardId: 'k1',
      description: 'TV',
      amount: '300.00',
      installmentCount: 3,
      purchasedOn: '2026-12-10',
      categoryId: 'c3',
      version: 1,
    })
  })

  it('deletes and returns to the card page', async () => {
    routes[DELETE] = () => new Response(null, { status: 204 })
    routes['GET /api/cards/k1'] = () => Response.json(visa)
    routes['GET /api/cards/k1/invoices'] = () => Response.json([])
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }))

    await waitFor(() => expect(location()).toBe('/cartoes/k1'))
    expect(countOf(DELETE)).toBe(1)
  })

  it('shows the detail of a 409 on delete', async () => {
    routes[DELETE] = json(409, { detail: LOCKED_DETAIL })
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }))

    expect(await screen.findByText(LOCKED_DETAIL)).toBeInTheDocument()
  })

  it('locks a purchase in a paid invoice: message, disabled fields, no delete, no save', async () => {
    await openEdit({ ...tv, locked: true })

    expect(screen.getByText(LOCKED_NOTICE)).toBeInTheDocument()
    for (const label of ['Cartão', 'Descrição', 'Valor total', 'Parcelas', 'Data da compra', 'Categoria']) {
      expect(field(label)).toBeDisabled()
    }
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Salvar' })).not.toBeInTheDocument()
  })

  it('shows the detail of a 409 on save', async () => {
    routes[SAVE] = json(409, { detail: LOCKED_DETAIL })
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(LOCKED_DETAIL)
    expect(location()).toBe('/compras/p1')
  })

  it('says when the purchase does not exist', async () => {
    serves()
    routes[ONE] = json(404, { detail: 'Compra não encontrada.' })
    await renderLoggedIn('/compras/p1')

    expect(await screen.findByText('Compra não encontrada.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voltar aos cartões' })).toHaveAttribute('href', '/cartoes')
  })

  it('offers to try again when the purchase fails to load', async () => {
    serves()
    routes[ONE] = networkFailure
    const user = await renderLoggedIn('/compras/p1')

    expect(await screen.findByText('Não foi possível carregar a compra.')).toBeInTheDocument()
    routes[ONE] = () => Response.json(tv)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByRole('heading', { name: 'Editar compra' })).toBeInTheDocument()
  })

  it('links back to the card page', async () => {
    await openEdit()

    expect(screen.getByRole('link', { name: 'Voltar ao cartão' })).toHaveAttribute('href', '/cartoes/k1')
  })
})

describe('a record that changed elsewhere', () => {
  it('keeps what was typed on a stale version', async () => {
    routes[SAVE] = staleVersion
    const user = await openEdit()
    routes[ONE] = () => Response.json({ ...tv, description: 'Televisão', amount: '450.00', version: 1 })

    await user.type(screen.getByLabelText('Descrição'), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(STALE_MESSAGE)
    expect(screen.getByRole('button', { name: 'Carregar a versão atual' })).toBeEnabled()
    expect(countOf(ONE)).toBe(2)
    expect(screen.getByLabelText('Descrição')).toHaveValue('TV novo')
    expect(screen.getByLabelText('Valor total')).toHaveValue('300,00')
  })

  it('reloads the current version on request', async () => {
    routes[SAVE] = staleVersion
    const user = await openEdit({ ...tv, version: 0 })
    await user.type(screen.getByLabelText('Descrição'), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByRole('alert')
    routes[ONE] = () => Response.json({ ...tv, description: 'Televisão', amount: '450.00', version: 1 })

    await user.click(screen.getByRole('button', { name: 'Carregar a versão atual' }))

    await waitFor(() => expect(screen.getByLabelText('Valor total')).toHaveValue('450,00'))
    expect(screen.getByLabelText('Descrição')).toHaveValue('Televisão')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByRole('alert')
    expect(bodiesOf(SAVE)).toHaveLength(2)
    expect(bodiesOf(SAVE)[1]).toMatchObject({ version: 1 })
  })
})
