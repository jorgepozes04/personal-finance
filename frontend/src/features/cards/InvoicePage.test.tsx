import { fireEvent, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Category } from '../../api/categories'
import type { InvoiceDetail } from '../../api/invoices'
import {
  bodiesOf,
  countOf,
  deferred,
  json,
  networkFailure,
  renderLoggedIn,
  routes,
  type UserEvents,
} from '../../test/renderApp'

const housing: Category = { id: 'c2', name: 'Moradia', type: 'EXPENSE', color: '#2563eb', archived: false, version: 0 }
const food: Category = { id: 'c3', name: 'Alimentação', type: 'EXPENSE', color: '#16a34a', archived: false, version: 0 }

const open: InvoiceDetail = {
  id: 'i1',
  cardId: 'k1',
  cardName: 'Nubank',
  dueMonth: '2027-01',
  closingOn: '2026-12-25',
  dueOn: '2027-01-05',
  paidOn: null,
  total: '130.00',
  status: 'OPEN',
  installments: [
    {
      purchaseId: 'p1',
      description: 'Sofá',
      purchasedOn: '2026-12-10',
      number: 2,
      count: 3,
      amount: '30.00',
      category: housing,
    },
    {
      purchaseId: 'p2',
      description: 'Arroz',
      purchasedOn: '2026-12-17',
      number: 1,
      count: 1,
      amount: '100.00',
      category: food,
    },
  ],
}
const closed: InvoiceDetail = { ...open, status: 'CLOSED' }
const paid: InvoiceDetail = { ...open, status: 'PAID', paidOn: '2027-01-05' }

const INVOICE = 'GET /api/invoices/i1'
const PAY = 'PUT /api/invoices/i1/payment'
const UNPAY = 'DELETE /api/invoices/i1/payment'

const serves = (invoice: InvoiceDetail) => {
  routes[INVOICE] = () => Response.json(invoice)
}

async function openInvoice(invoice: InvoiceDetail = closed) {
  serves(invoice)
  const user = await renderLoggedIn('/faturas/i1')
  await screen.findByRole('heading', { name: 'Fatura de janeiro de 2027' })
  return user
}

async function startPayment(user: UserEvents) {
  await user.click(screen.getByRole('button', { name: 'Pagar fatura' }))
}

const plain = (element: HTMLElement) => element.textContent?.replaceAll('\u00a0', ' ')

// Real browsers drop the focus from a button that becomes disabled, jsdom does not.
async function blurWhileDisabled() {
  await new Promise((resolve) => setTimeout(resolve, 20))
  if (document.activeElement instanceof HTMLElement) document.activeElement.blur()
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 26, 12))
})

afterEach(() => {
  vi.useRealTimers()
})

describe('invoice page', () => {
  it('shows the card, the due date, the status and the total', async () => {
    await openInvoice(open)

    expect(screen.getByRole('heading', { name: 'Fatura de janeiro de 2027' })).toBeInTheDocument()
    expect(screen.getByText('Vence em 05/01/2027')).toBeInTheDocument()
    expect(screen.getByText('Aberta')).toBeInTheDocument()
    expect(plain(screen.getByTestId('invoice-total'))).toBe('R$ 130,00')
    expect(screen.getByRole('link', { name: 'Nubank' })).toHaveAttribute('href', '/cartoes/k1')
  })

  it('shows each installment linked to its purchase', async () => {
    await openInvoice(open)

    const sofa = screen.getByRole('link', { name: 'Sofá' })
    expect(sofa).toHaveAttribute('href', '/compras/p1')
    const item = sofa.closest('li') as HTMLElement
    expect(item).toHaveTextContent('Parcela 2 de 3')
    expect(item).toHaveTextContent('10/12/2026')
    expect(item).toHaveTextContent('Moradia')
    expect(plain(item)).toContain('R$ 30,00')
    const rice = screen.getByRole('link', { name: 'Arroz' }).closest('li') as HTMLElement
    expect(rice).toHaveTextContent('Parcela 1 de 1')
    expect(rice).toHaveTextContent('Alimentação')
  })

  it('says when an open invoice closes and offers no payment', async () => {
    await openInvoice(open)

    expect(screen.getByText('A fatura fecha em 25/12/2026.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pagar fatura' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Desfazer pagamento' })).not.toBeInTheDocument()
  })

  it('offers to pay a closed and an overdue invoice', async () => {
    await openInvoice({ ...closed, status: 'OVERDUE' })

    expect(screen.getByText('Vencida')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Pagar fatura' })).toBeInTheDocument()
  })

  it('asks for the date, starting from today, and pays', async () => {
    const user = await openInvoice()
    routes[PAY] = () => {
      serves(paid)
      return Response.json(paid)
    }

    await startPayment(user)
    expect(screen.getByLabelText('Data do pagamento')).toHaveValue('26/12/2026')
    expect(countOf(PAY)).toBe(0)
    fireEvent.change(screen.getByLabelText('Data do pagamento'), { target: { value: '14/12/2026' } })
    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    expect(await screen.findByText('Paga em 05/01/2027')).toBeInTheDocument()
    expect(bodiesOf(PAY)).toEqual([{ paidOn: '2026-12-14' }])
    expect(screen.getByRole('button', { name: 'Desfazer pagamento' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pagar fatura' })).not.toBeInTheDocument()
    expect(countOf(INVOICE)).toBe(2)
  })

  it('pays with today when the date is not changed', async () => {
    const user = await openInvoice()
    routes[PAY] = () => {
      serves(paid)
      return Response.json(paid)
    }

    await startPayment(user)
    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    await screen.findByText('Paga em 05/01/2027')
    expect(bodiesOf(PAY)).toEqual([{ paidOn: '2026-12-26' }])
  })

  it('does not send an invalid date', async () => {
    const user = await openInvoice()
    await startPayment(user)
    fireEvent.change(screen.getByLabelText('Data do pagamento'), { target: { value: '31/02/2026' } })

    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    expect(screen.getByLabelText('Data do pagamento')).toHaveAccessibleDescription('Informe uma data válida.')
    expect(screen.getByLabelText('Data do pagamento')).toHaveFocus()
    expect(countOf(PAY)).toBe(0)
  })

  it('cancels without paying and gives the focus back', async () => {
    const user = await openInvoice()
    await startPayment(user)

    await user.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByLabelText('Data do pagamento')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Pagar fatura' })).toHaveFocus()
    expect(countOf(PAY)).toBe(0)
  })

  it('shows a paid invoice with the payment date and undoes it', async () => {
    const user = await openInvoice(paid)
    routes[UNPAY] = () => {
      serves(closed)
      return Response.json(closed)
    }

    expect(screen.getByText('Paga em 05/01/2027')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pagar fatura' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Desfazer pagamento' }))

    expect(await screen.findByRole('button', { name: 'Pagar fatura' })).toBeInTheDocument()
    expect(screen.queryByText(/Paga em/)).not.toBeInTheDocument()
    expect(countOf(UNPAY)).toBe(1)
  })

  it('disables the buttons while the request runs and gives the focus back', async () => {
    const user = await openInvoice()
    const request = deferred()
    routes[PAY] = async () => {
      await blurWhileDisabled()
      return request.promise
    }

    await startPayment(user)
    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    expect(screen.getByRole('button', { name: 'Pagar fatura' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Confirmar' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled()
    serves(paid)
    request.resolve(Response.json(paid))
    const undo = await screen.findByRole('button', { name: 'Desfazer pagamento' })
    await waitFor(() => expect(undo).toHaveFocus())
  })

  it('gives the focus back after undoing', async () => {
    const user = await openInvoice(paid)
    routes[UNPAY] = async () => {
      await blurWhileDisabled()
      serves(closed)
      return Response.json(closed)
    }

    await user.click(screen.getByRole('button', { name: 'Desfazer pagamento' }))

    const pay = await screen.findByRole('button', { name: 'Pagar fatura' })
    await waitFor(() => expect(pay).toHaveFocus())
  })

  it('shows the detail of a 409 and keeps the form', async () => {
    const user = await openInvoice()
    routes[PAY] = async () => {
      await blurWhileDisabled()
      return Response.json({ status: 409, title: 'Conflict', detail: 'A fatura ainda não fechou.' }, { status: 409 })
    }

    await startPayment(user)
    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('A fatura ainda não fechou.')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Confirmar' })).toHaveFocus())
    expect(screen.getByRole('button', { name: 'Confirmar' })).toBeEnabled()
  })

  it.each([
    'A data não pode estar no futuro.',
    'O pagamento não pode ser antes do fechamento da fatura.',
  ])('shows a refused date beside the field: %s', async (message) => {
    const user = await openInvoice()
    routes[PAY] = async () => {
      await blurWhileDisabled()
      return Response.json({ status: 400, title: 'Bad Request', errors: { paidOn: message } }, { status: 400 })
    }

    await startPayment(user)
    await user.click(screen.getByRole('button', { name: 'Confirmar' }))

    const date = screen.getByLabelText('Data do pagamento')
    await waitFor(() => expect(date).toHaveAccessibleDescription(message))
    expect(date).toHaveFocus()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('shows a failure to undo', async () => {
    const user = await openInvoice(paid)
    routes[UNPAY] = json(502, {})

    await user.click(screen.getByRole('button', { name: 'Desfazer pagamento' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível concluir. Tente novamente.')
  })

  it('says when the invoice does not exist', async () => {
    routes[INVOICE] = json(404, { status: 404, title: 'Not Found', detail: 'Fatura não encontrada.' })
    await renderLoggedIn('/faturas/i1')

    expect(await screen.findByRole('alert')).toHaveTextContent('Fatura não encontrada.')
    expect(screen.getByRole('link', { name: 'Voltar aos cartões' })).toHaveAttribute('href', '/cartoes')
  })

  it('offers to try again when the load fails', async () => {
    routes[INVOICE] = networkFailure
    const user = await renderLoggedIn('/faturas/i1')

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar a fatura.')
    serves(open)
    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }))

    expect(await screen.findByRole('heading', { name: 'Fatura de janeiro de 2027' })).toBeInTheDocument()
  })

  it('keeps the invoice and warns when a refresh fails', async () => {
    const user = await openInvoice(paid)
    routes[UNPAY] = () => {
      routes[INVOICE] = networkFailure
      return Response.json(closed)
    }

    await user.click(screen.getByRole('button', { name: 'Desfazer pagamento' }))

    expect(await screen.findByText('Não foi possível atualizar. Os dados podem estar desatualizados.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Sofá' })).toBeInTheDocument()
  })
})
