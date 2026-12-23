import { formatAmount } from './money'
import { addMonths } from './dates'

const pad = (value: number) => String(value).padStart(2, '0')

const daysIn = (month: string) => {
  const [year, number] = month.split('-').map(Number)
  return new Date(Date.UTC(year, number, 0)).getUTCDate()
}

const dayIn = (month: string, day: number) => `${month}-${pad(Math.min(day, daysIn(month)))}`

// The invoice that receives the first installment, by the same rule as the API's InstallmentPlan:
// a purchase before the closing date goes to the invoice that closes in its month, on that date or
// later to the next one. A short month closes and is due on its last day.
export function firstInvoice(closingDay: number, dueDay: number, purchasedOn: string) {
  const purchaseMonth = purchasedOn.slice(0, 7)
  const closesThisMonth = purchasedOn < dayIn(purchaseMonth, closingDay)
  const closingMonth = closesThisMonth ? purchaseMonth : addMonths(purchaseMonth, 1)
  const dueMonth = dueDay > closingDay ? closingMonth : addMonths(closingMonth, 1)
  const dueOn = dayIn(dueMonth, dueDay)
  return { closingOn: dayIn(closingMonth, closingDay), dueOn, dueMonth: dueOn.slice(0, 7) }
}

// The amount ("1234.5") in whole cents, never through a floating point number of reais.
function toCents(amount: string): number | null {
  const match = /^(\d{1,10})(?:\.(\d{1,2}))?$/.exec(amount)
  if (!match) return null
  return Number(match[1]) * 100 + Number((match[2] ?? '').padEnd(2, '0'))
}

// Cents of each installment: the total divided and rounded down, the remainder on the first.
// Null when the amount is unusable or a part would be below one cent.
export function splitInstallments(amount: string, count: number): number[] | null {
  const cents = toCents(amount)
  if (cents === null || !Number.isInteger(count) || count < 1) return null
  const each = Math.floor(cents / count)
  if (each < 1) return null
  return Array.from({ length: count }, (_, index) => (index === 0 ? each + (cents - each * count) : each))
}

function centsToAmount(cents: number): string {
  return `${Math.floor(cents / 100)}.${pad(cents % 100)}`
}

const plainNumber = (cents: number) => formatAmount(centsToAmount(cents)).replace(/^R\$\s*/, '')

export function installmentHint(amount: string | null, count: number): string | null {
  if (amount === null || count < 2) return null
  const parts = splitInstallments(amount, count)
  if (!parts) return null
  if (parts[0] === parts[1]) return `${count}x de ${formatAmount(centsToAmount(parts[0]))}`
  return `${plainNumber(parts[0])} na primeira e ${plainNumber(parts[1])} nas demais`
}
