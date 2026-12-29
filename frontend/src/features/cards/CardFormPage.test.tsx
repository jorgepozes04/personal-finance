import { screen, waitFor } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { Card } from '../../api/cards'
import {
  bodiesOf,
  countOf,
  deferred,
  json,
  networkFailure,
  queryClient,
  renderLoggedIn,
  routes,
  status,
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
  version: 3,
}

const CREATE = 'POST /api/cards'
const ONE = 'GET /api/cards/k1'
const SAVE = 'PUT /api/cards/k1'
const DELETE = 'DELETE /api/cards/k1'

const INVALID_DAY = 'Informe um dia de 1 a 31.'
const INVALID_AMOUNT = 'Informe um valor válido, como 1.234,56.'
const NOT_FOUND = 'Cartão não encontrado.'
const HAS_PURCHASES = 'Este cartão tem compras. Arquive-o em vez de excluir.'

const location = () => screen.getByTestId('location').textContent
const field = (label: string) => screen.getByLabelText<HTMLInputElement>(label)
const save = (user: UserEvents) => user.click(screen.getByRole('button', { name: 'Salvar' }))

async function openNew() {
  routes['GET /api/cards'] = () => Response.json([])
  const user = await renderLoggedIn('/cartoes/novo')
  await screen.findByRole('heading', { name: 'Novo cartão' })
  return user
}

async function openEdit(card: Card = visa) {
  routes['GET /api/cards'] = () => Response.json([card])
  routes[ONE] = () => Response.json(card)
  const user = await renderLoggedIn('/cartoes/k1/editar')
  await screen.findByRole('heading', { name: 'Editar cartão' })
  return user
}

async function fill(user: UserEvents, { closing = '25', due = '5' } = {}) {
  await user.type(field('Nome'), 'Visa')
  await user.type(field('Limite'), '500000')
  await user.type(field('Dia do fechamento'), closing)
  await user.type(field('Dia do vencimento'), due)
}

async function blurWhileDisabled() {
  await new Promise((resolve) => setTimeout(resolve, 20))
  if (document.activeElement instanceof HTMLElement) document.activeElement.blur()
}

describe('creating a card', () => {
  it('has the fields, a hint on the closing day, and no archive or delete', async () => {
    await openNew()

    expect(field('Nome')).toHaveValue('')
    expect(field('Limite')).toHaveValue('')
    expect(field('Dia do fechamento')).toHaveAccessibleDescription(
      'Compras a partir deste dia vão para a fatura seguinte.',
    )
    expect(field('Dia do vencimento')).toBeInTheDocument()
    expect(screen.queryByLabelText('Arquivado')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
    expect(screen.queryByText('Mudar os dias vale para as próximas faturas.')).not.toBeInTheDocument()
  })

  it('sends the limit as a string and the days as numbers, and returns to the list', async () => {
    routes[CREATE] = () => Response.json(visa, { status: 201 })
    const user = await openNew()
    await fill(user)

    await save(user)

    await waitFor(() => expect(location()).toBe('/cartoes'))
    expect(bodiesOf(CREATE)).toEqual([{ name: 'Visa', limit: '5000.00', closingDay: 25, dueDay: 5 }])
  })

  it.each(['0', '32', '1.5', 'abc', ''])('refuses the day "%s" without sending anything', async (day) => {
    const user = await openNew()
    await fill(user, { closing: '10', due: '5' })
    await user.clear(field('Dia do fechamento'))
    if (day !== '') await user.type(field('Dia do fechamento'), day)

    await save(user)

    expect(field('Dia do fechamento')).toHaveAccessibleDescription(new RegExp(`${INVALID_DAY}$`))
    expect(field('Dia do fechamento')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
  })

  it('refuses an invalid due day and limit, showing both and focusing the first', async () => {
    const user = await openNew()
    await user.type(field('Nome'), 'Visa')
    await user.type(field('Dia do fechamento'), '10')
    await user.type(field('Dia do vencimento'), '40')

    await save(user)

    expect(screen.getByText(INVALID_AMOUNT)).toBeInTheDocument()
    expect(field('Dia do vencimento')).toHaveAccessibleDescription(new RegExp(`${INVALID_DAY}$`))
    expect(field('Limite')).toHaveFocus()
    expect(countOf(CREATE)).toBe(0)
  })

  it('shows the field errors from the API and focuses the first', async () => {
    routes[CREATE] = async () => {
      await blurWhileDisabled()
      return Response.json(
        {
          detail: 'Dados inválidos.',
          errors: { name: 'Já existe um cartão com este nome.', limit: 'Limite recusado.', dueDay: 'Dia recusado.' },
        },
        { status: 400 },
      )
    }
    const user = await openNew()
    await fill(user)

    await save(user)

    await waitFor(() => expect(field('Nome')).toHaveFocus())
    expect(field('Nome')).toHaveAccessibleDescription('Já existe um cartão com este nome.')
    expect(field('Limite')).toHaveAccessibleDescription(/Limite recusado\.$/)
    expect(field('Dia do vencimento')).toHaveAccessibleDescription(/Dia recusado\.$/)
    expect(screen.queryByText('Dados inválidos.')).not.toBeInTheDocument()
  })

  it('replaces the errors of the API with its own when the next attempt is not sent', async () => {
    routes[CREATE] = json(400, { errors: { name: 'Informe um nome.' } })
    const user = await openNew()
    await fill(user)
    await save(user)
    await screen.findByText('Informe um nome.')

    await user.clear(field('Limite'))
    await save(user)

    expect(field('Limite')).toHaveFocus()
    expect(screen.queryByText('Informe um nome.')).not.toBeInTheDocument()
    expect(countOf(CREATE)).toBe(1)
  })

  it('shows a failure and gives the focus back to the button', async () => {
    routes[CREATE] = async () => {
      await blurWhileDisabled()
      return new Response(null, { status: 502 })
    }
    const user = await openNew()
    await fill(user)

    await save(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvar' })).toHaveFocus())
    expect(field('Nome')).toHaveValue('Visa')
  })

  it('disables saving while the request runs', async () => {
    const request = deferred()
    routes[CREATE] = () => request.promise
    const user = await openNew()
    await fill(user)

    await save(user)

    expect(screen.getByRole('button', { name: 'Salvar' })).toBeDisabled()
    request.resolve(Response.json(visa, { status: 201 }))
    await waitFor(() => expect(location()).toBe('/cartoes'))
  })
})

describe('editing a card', () => {
  it('loads the values, says what changing the days reaches, and offers to archive', async () => {
    await openEdit()

    expect(field('Nome')).toHaveValue('Visa')
    expect(field('Limite')).toHaveValue('5.000,00')
    expect(field('Dia do fechamento')).toHaveValue('25')
    expect(field('Dia do vencimento')).toHaveValue('5')
    expect(field('Arquivado')).not.toBeChecked()
    expect(screen.getByText('Mudar os dias vale para as próximas faturas.')).toBeInTheDocument()
  })

  it('archives with the checkbox, sends the whole card and returns to the list', async () => {
    routes[SAVE] = () => Response.json({ ...visa, archived: true })
    const user = await openEdit()

    await user.click(field('Arquivado'))
    await save(user)

    await waitFor(() => expect(location()).toBe('/cartoes'))
    expect(bodiesOf(SAVE)).toEqual([
      { name: 'Visa', limit: '5000.00', closingDay: 25, dueDay: 5, archived: true, version: 3 },
    ])
  })

  it('sends the version it loaded even after a background refresh brings a newer one', async () => {
    routes[SAVE] = () => Response.json(visa)
    const user = await openEdit()
    routes[ONE] = () => Response.json({ ...visa, name: 'Visa nova', version: 4 })

    await queryClient.refetchQueries({ queryKey: ['card', 'k1'] })
    await waitFor(() => expect(queryClient.getQueryData<Card>(['card', 'k1'])?.version).toBe(4))
    await save(user)

    await waitFor(() => expect(bodiesOf(SAVE)).toHaveLength(1))
    expect(bodiesOf(SAVE)[0]).toEqual({ name: 'Visa', limit: '5000.00', closingDay: 25, dueDay: 5, archived: false, version: 3 })
  })

  it('refreshes the list and the card after saving', async () => {
    routes[SAVE] = () => Response.json(visa)
    const user = await openEdit()
    queryClient.setQueryData(['cards'], [])
    queryClient.setQueryData(['card', 'k2'], {})
    routes['GET /api/cards'] = () => deferred().promise

    await save(user)

    await waitFor(() => expect(location()).toBe('/cartoes'))
    expect(queryClient.getQueryState(['cards'])?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(['card', 'k2'])?.isInvalidated).toBe(true)
  })

  it('keeps what was typed when a background refresh fails', async () => {
    const user = await openEdit()
    await user.type(field('Nome'), ' novo')
    routes[ONE] = status(502)

    await queryClient.refetchQueries({ queryKey: ['card'] })
    await waitFor(() => expect(queryClient.getQueryState(['card', 'k1'])?.status).toBe('error'))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(field('Nome')).toHaveValue('Visa novo')
  })

  it('shows the API message when the card disappeared before saving', async () => {
    routes[SAVE] = () => {
      routes[ONE] = json(404, { detail: NOT_FOUND })
      return Response.json({ detail: NOT_FOUND }, { status: 404 })
    }
    const user = await openEdit()

    await save(user)

    expect(await screen.findByRole('alert')).toHaveTextContent(NOT_FOUND)
    expect(field('Nome')).toHaveValue('Visa')
    expect(screen.getByRole('link', { name: 'Voltar aos cartões' })).toBeInTheDocument()
  })

  it('asks before deleting, and cancelling deletes nothing', async () => {
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    expect(screen.getByText('Excluir este cartão?')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByText('Excluir este cartão?')).not.toBeInTheDocument()
    expect(countOf(DELETE)).toBe(0)
  })

  it('deletes after confirmation and returns to the list', async () => {
    routes[DELETE] = () => {
      routes[ONE] = json(404, { detail: NOT_FOUND })
      return new Response(null, { status: 204 })
    }
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }))

    await waitFor(() => expect(location()).toBe('/cartoes'))
    expect(countOf(DELETE)).toBe(1)
  })

  it('shows why a card with purchases cannot be deleted', async () => {
    routes[DELETE] = json(409, { detail: HAS_PURCHASES })
    const user = await openEdit()

    await user.click(screen.getByRole('button', { name: 'Excluir' }))
    await user.click(screen.getByRole('button', { name: 'Confirmar exclusão' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(HAS_PURCHASES)
    expect(location()).toBe('/cartoes/k1/editar')
  })

  it('says when the card does not exist, with a way back', async () => {
    routes['GET /api/cards/k9'] = json(404, { detail: NOT_FOUND })
    await renderLoggedIn('/cartoes/k9/editar')

    expect(await screen.findByRole('alert')).toHaveTextContent(NOT_FOUND)
    expect(screen.getByRole('link', { name: 'Voltar aos cartões' })).toHaveAttribute('href', '/cartoes')
  })

  it('offers to try again when loading fails', async () => {
    routes[ONE] = networkFailure
    const user = await renderLoggedIn('/cartoes/k1/editar')

    expect(await screen.findByText('Não foi possível carregar o cartão.')).toBeInTheDocument()
    routes[ONE] = () => Response.json(visa)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByLabelText('Nome')).toHaveValue('Visa')
  })
})

describe('a record that changed elsewhere', () => {
  it('keeps what was typed on a stale version', async () => {
    routes[SAVE] = staleVersion
    const user = await openEdit()
    routes[ONE] = () => Response.json({ ...visa, name: 'Visa Gold', limit: '7000.00', version: 1 })

    await user.type(screen.getByLabelText('Nome'), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(STALE_MESSAGE)
    expect(screen.getByRole('button', { name: 'Carregar a versão atual' })).toBeEnabled()
    expect(countOf(ONE)).toBe(2)
    expect(screen.getByLabelText('Nome')).toHaveValue('Visa novo')
    expect(screen.getByLabelText('Limite')).toHaveValue('5.000,00')
  })

  it('reloads the current version on request', async () => {
    routes[SAVE] = staleVersion
    const user = await openEdit({ ...visa, version: 0 })
    await user.type(screen.getByLabelText('Nome'), ' novo')
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByRole('alert')
    routes[ONE] = () => Response.json({ ...visa, name: 'Visa Gold', limit: '7000.00', version: 1 })

    await user.click(screen.getByRole('button', { name: 'Carregar a versão atual' }))

    await waitFor(() => expect(screen.getByLabelText('Limite')).toHaveValue('7.000,00'))
    expect(screen.getByLabelText('Nome')).toHaveValue('Visa Gold')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Salvar' }))
    await screen.findByRole('alert')
    expect(bodiesOf(SAVE)).toHaveLength(2)
    expect(bodiesOf(SAVE)[1]).toMatchObject({ version: 1 })
  })
})
