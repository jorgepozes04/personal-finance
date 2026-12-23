import { apiFetch } from './client'
import { sendJson } from './json'
import type { components } from './schema'

export type Invoice = components['schemas']['InvoiceResponse']
export type InvoiceDetail = components['schemas']['InvoiceDetailResponse']
export type InvoiceInstallment = components['schemas']['InvoiceInstallmentResponse']

export const INVOICE_STATUS: Record<Invoice['status'], string> = {
  OPEN: 'Aberta',
  CLOSED: 'Fechada',
  OVERDUE: 'Vencida',
  PAID: 'Paga',
}

export function fetchCardInvoices(cardId: string): Promise<Invoice[]> {
  return apiFetch<Invoice[]>(`/api/cards/${encodeURIComponent(cardId)}/invoices`)
}

export function fetchInvoices(month: string): Promise<Invoice[]> {
  return apiFetch<Invoice[]>(`/api/invoices?month=${encodeURIComponent(month)}`)
}

export function fetchInvoice(id: string): Promise<InvoiceDetail> {
  return apiFetch<InvoiceDetail>(`/api/invoices/${encodeURIComponent(id)}`)
}

export function payInvoice(id: string, paidOn: string): Promise<Invoice> {
  return sendJson<Invoice>('PUT', `/api/invoices/${encodeURIComponent(id)}/payment`, { paidOn })
}

export function unpayInvoice(id: string): Promise<Invoice> {
  return apiFetch<Invoice>(`/api/invoices/${encodeURIComponent(id)}/payment`, { method: 'DELETE' })
}
