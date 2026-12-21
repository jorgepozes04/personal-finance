const MONTH = /^(\d{4})-(0[1-9]|1[0-2])$/

// The range the API accepts (SupportedDates).
const FIRST_MONTH = '2000-01'
const LAST_MONTH = '2100-12'

export const INVALID_DATE = 'Informe uma data válida.'

const pad = (value: number) => String(value).padStart(2, '0')

// The machine's own day: toISOString() would give the UTC one, which in Brazil is already
// tomorrow after 21:00.
export function today(): string {
  const now = new Date()
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

export function currentMonth(): string {
  return today().slice(0, 7)
}

export function isMonth(text: string | null): text is string {
  return text !== null && MONTH.test(text) && text >= FIRST_MONTH && text <= LAST_MONTH
}

export function addMonths(month: string, count: number): string {
  const [year, number] = month.split('-').map(Number)
  const index = year * 12 + (number - 1) + count
  return `${Math.floor(index / 12)}-${pad((index % 12) + 1)}`
}

export function formatDate(date: string): string {
  const [year, month, day] = date.split('-')
  return `${day}/${month}/${year}`
}

export function formatPeriod(start: string, end: string | null): string {
  return end ? `De ${formatDate(start)} a ${formatDate(end)}` : `Desde ${formatDate(start)}`
}

export function formatMonth(month: string): string {
  const [year, number] = month.split('-').map(Number)
  return new Intl.DateTimeFormat('pt-BR', { month: 'long', year: 'numeric', timeZone: 'UTC' }).format(
    new Date(Date.UTC(year, number - 1, 1)),
  )
}
