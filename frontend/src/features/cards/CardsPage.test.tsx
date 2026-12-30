import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { Card } from '../../api/cards'
import { countOf, deferred, networkFailure, queryClient, renderLoggedIn, routes, status } from '../../test/renderApp'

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
const old: Card = { ...visa, id: 'k2', name: 'Antigo', archived: true }

const LIST = 'GET /api/cards'
const OUTDATED = 'Não foi possível atualizar. Os dados podem estar desatualizados.'

function serves(cards: Card[]) {
  routes[LIST] = () => Response.json(cards)
}

async function openList(cards: Card[] = [visa, old]) {
  serves(cards)
  const user = await renderLoggedIn('/cartoes')
  await waitFor(() => expect(screen.queryByText('Carregando...')).not.toBeInTheDocument())
  return user
}

const row = (name: string) => screen.getByText(name).closest('li') as HTMLElement

describe('card list', () => {
  it('is reachable from the navigation, between fixed entries and categories', async () => {
    serves([])
    const user = await renderLoggedIn()

    const links = within(screen.getByRole('navigation', { name: 'Principal' })).getAllByRole('link')
    expect(links.map((link) => link.textContent)).toEqual(['Início', 'Lançamentos', 'Fixos', 'Cartões', 'Categorias'])
    await user.click(links[3])

    expect(await screen.findByRole('heading', { name: 'Cartões' })).toBeInTheDocument()
  })

  it('shows each card with its limit, available limit and days, linked to its page', async () => {
    await openList()

    const card = within(row('Visa'))
    expect(card.getByText(/Limite R\$\s5\.000,00/)).toBeInTheDocument()
    expect(card.getByText(/Disponível R\$\s4\.400,00/)).toBeInTheDocument()
    expect(card.getByText('Fecha dia 25 · vence dia 5')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Visa' })).toHaveAttribute('href', '/cartoes/k1')
    expect(screen.getByRole('link', { name: 'Novo cartão' })).toHaveAttribute('href', '/cartoes/novo')
  })

  it('links each card to its edit form', async () => {
    await openList()

    expect(screen.getByRole('link', { name: 'Editar Visa' })).toHaveAttribute('href', '/cartoes/k1/editar')
  })

  it('keeps archived cards apart, collapsed', async () => {
    const user = await openList()

    const archived = within(screen.getByRole('region', { name: 'Arquivados' }))
    expect(archived.getByText('Antigo')).not.toBeVisible()
    expect(archived.queryByText('Visa')).not.toBeInTheDocument()
    await user.click(archived.getByText('Arquivados (1)'))

    expect(archived.getByRole('link', { name: 'Antigo' })).toBeVisible()
  })

  it('has no archived section when no card is archived', async () => {
    await openList([visa])

    expect(screen.queryByRole('region', { name: 'Arquivados' })).not.toBeInTheDocument()
  })

  it('says when there are no cards', async () => {
    await openList([])

    expect(screen.getByText('Nenhum cartão.')).toBeInTheDocument()
  })

  it('does not say there are no cards when all of them are archived', async () => {
    await openList([old])

    expect(screen.queryByText('Nenhum cartão.')).not.toBeInTheDocument()
    expect(screen.getByText('Nenhum cartão ativo.')).toBeInTheDocument()
  })

  it('shows progress while loading', async () => {
    routes[LIST] = () => deferred().promise
    await renderLoggedIn('/cartoes')

    expect(await screen.findByText('Carregando...')).toBeInTheDocument()
  })

  it('offers to try again when loading fails', async () => {
    routes[LIST] = networkFailure
    const user = await renderLoggedIn('/cartoes')

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os cartões.')
    serves([visa])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByText('Visa')).toBeInTheDocument()
  })

  it('keeps the list and warns when a background refresh fails, until one succeeds', async () => {
    const user = await openList()
    routes[LIST] = status(502)
    await queryClient.refetchQueries({ queryKey: ['cards'] })

    expect(await screen.findByRole('alert')).toHaveTextContent(OUTDATED)
    expect(screen.getByText('Visa')).toBeInTheDocument()
    serves([])
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(screen.queryByText('Visa')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Cartões' })).toHaveFocus()
  })

  it('keeps the warning and the focus on the button when trying again fails', async () => {
    const user = await openList()
    routes[LIST] = status(502)
    await queryClient.refetchQueries({ queryKey: ['cards'] })

    await user.click(await screen.findByRole('button', { name: 'Tentar novamente' }))

    await waitFor(() => expect(countOf(LIST)).toBe(3))
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(screen.getByRole('alert')).toHaveTextContent(OUTDATED)
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toHaveFocus()
  })
})
