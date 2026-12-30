import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { Card } from '../../api/cards'
import type { Invoice } from '../../api/invoices'
import { countOf, json, networkFailure, queryClient, renderLoggedIn, routes, status } from '../../test/renderApp'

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

function invoice(id: string, dueMonth: string, status: Invoice['status'], total: string): Invoice {
  const dueOn = `${dueMonth}-05`
  return {
    id,
    cardId: 'k1',
    cardName: 'Visa',
    dueMonth,
    closingOn: '2026-12-25',
    dueOn,
    paidOn: status === 'PAID' ? '2026-12-26' : null,
    total,
    status,
  }
}

const january = invoice('i1', '2027-01', 'OPEN', '300.00')
const december = invoice('i0', '2026-12', 'OVERDUE', '80.50')
const november = invoice('i9', '2026-11', 'CLOSED', '10.00')
const october = invoice('i8', '2026-10', 'PAID', '45.00')

const CARD = 'GET /api/cards/k1'
const INVOICES = 'GET /api/cards/k1/invoices'

async function open(invoices: Invoice[] = [january], card: Card = visa) {
  routes[CARD] = () => Response.json(card)
  routes[INVOICES] = () => Response.json(invoices)
  const user = await renderLoggedIn('/cartoes/k1')
  await screen.findByRole('heading', { name: card.name })
  await waitFor(() => expect(screen.queryByText('Carregando faturas...')).not.toBeInTheDocument())
  return user
}

const OUTDATED = 'Não foi possível atualizar. Os dados podem estar desatualizados.'

const plain = (element: HTMLElement) => element.textContent?.replaceAll('\u00a0', ' ')

describe('card page', () => {
  it('shows the limits and the days, with links to edit the card and add a purchase', async () => {
    await open()

    expect(screen.getByText(/Limite R\$\s5\.000,00/)).toBeInTheDocument()
    expect(screen.getByText(/Disponível R\$\s4\.400,00/)).toBeInTheDocument()
    expect(screen.getByText('Fecha dia 25 · vence dia 5')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Nova compra' })).toHaveAttribute('href', '/compras/nova?cartao=k1')
    expect(screen.getByRole('link', { name: 'Editar cartão' })).toHaveAttribute('href', '/cartoes/k1/editar')
  })

  it('shows each unpaid invoice with its due date, total and status, linked to it', async () => {
    await open([december, january, november])

    const link = screen.getByRole('link', { name: 'Fatura de janeiro de 2027' })
    expect(link).toHaveAttribute('href', '/faturas/i1')
    const item = link.closest('li') as HTMLElement
    expect(item).toHaveTextContent('Vence 05/01/2027')
    expect(plain(item)).toContain('R$ 300,00')
    expect(item).toHaveTextContent('Aberta')
    expect(within(screen.getByRole('link', { name: 'Fatura de dezembro de 2026' }).closest('li')!).getByText('Vencida'))
      .toBeInTheDocument()
    expect(within(screen.getByRole('link', { name: 'Fatura de novembro de 2026' }).closest('li')!).getByText('Fechada'))
      .toBeInTheDocument()
  })

  it('keeps paid invoices in a collapsed section', async () => {
    const user = await open([october, january])

    const paid = within(screen.getByRole('region', { name: 'Pagas' }))
    expect(paid.getByText('Fatura de outubro de 2026')).not.toBeVisible()
    expect(screen.getByRole('link', { name: 'Fatura de janeiro de 2027' })).toBeVisible()
    await user.click(paid.getByText('Pagas (1)'))

    const link = paid.getByRole('link', { name: 'Fatura de outubro de 2026' })
    expect(link).toBeVisible()
    expect(link).toHaveAttribute('href', '/faturas/i8')
    expect(link.closest('li')).toHaveTextContent('Paga')
  })

  it('has no paid section when nothing is paid', async () => {
    await open([january])

    expect(screen.queryByRole('region', { name: 'Pagas' })).not.toBeInTheDocument()
  })

  it('says when the card has no purchases', async () => {
    await open([])

    expect(screen.getByText('Nenhuma compra neste cartão.')).toBeInTheDocument()
  })

  it('offers no new purchase on an archived card, but still shows its invoices', async () => {
    await open([january], { ...visa, archived: true })

    expect(screen.getByText('Cartão arquivado.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Nova compra' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Fatura de janeiro de 2027' })).toBeInTheDocument()
  })

  it('says when the card does not exist', async () => {
    routes[CARD] = json(404, { detail: 'Cartão não encontrado.' })
    routes[INVOICES] = json(404, { detail: 'Cartão não encontrado.' })
    await renderLoggedIn('/cartoes/k1')

    expect(await screen.findByText('Cartão não encontrado.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voltar aos cartões' })).toHaveAttribute('href', '/cartoes')
  })

  it('offers to try again when the card fails to load', async () => {
    routes[CARD] = networkFailure
    routes[INVOICES] = () => Response.json([])
    const user = await renderLoggedIn('/cartoes/k1')

    expect(await screen.findByText('Não foi possível carregar o cartão.')).toBeInTheDocument()
    routes[CARD] = () => Response.json(visa)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByRole('heading', { name: 'Visa' })).toBeInTheDocument()
  })

  it('offers to try again when the invoices fail to load', async () => {
    routes[CARD] = () => Response.json(visa)
    routes[INVOICES] = networkFailure
    const user = await renderLoggedIn('/cartoes/k1')

    expect(await screen.findByText('Não foi possível carregar as faturas.')).toBeInTheDocument()
    routes[INVOICES] = () => Response.json([january])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByRole('link', { name: 'Fatura de janeiro de 2027' })).toBeInTheDocument()
    expect(countOf(INVOICES)).toBe(2)
    expect(queryClient.getQueryState(['invoices', 'card', 'k1'])?.status).toBe('success')
  })

  it('showsWhenRefreshingTheCardFails', async () => {
    const user = await open()
    routes[CARD] = status(502)
    await queryClient.refetchQueries({ queryKey: ['card', 'k1'] })

    expect(await screen.findByRole('alert')).toHaveTextContent(OUTDATED)
    expect(screen.getByRole('heading', { name: 'Visa' })).toBeInTheDocument()
    routes[CARD] = () => Response.json(visa)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(screen.getByRole('heading', { name: 'Visa' })).toHaveFocus()
  })

  it('warns when refreshing the invoices fails, and keeps them on screen', async () => {
    const user = await open()
    routes[INVOICES] = status(502)
    await queryClient.refetchQueries({ queryKey: ['invoices', 'card', 'k1'] })

    expect(await screen.findByRole('alert')).toHaveTextContent(OUTDATED)
    expect(screen.getByRole('link', { name: 'Fatura de janeiro de 2027' })).toBeInTheDocument()
    routes[INVOICES] = () => Response.json([january])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(screen.getByRole('heading', { name: 'Faturas' })).toHaveFocus()
  })
})
