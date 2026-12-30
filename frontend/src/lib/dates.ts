const MONTH = /^(\d{4})-(0[1-9]|1[0-2])$/

// The range the API accepts (SupportedDates).
const FIRST_MONTH = '2000-01'
const LAST_MONTH = '2100-12'

export const INVALID_DATE = 'Informe uma data válida.'

export const pad = (value: number) => String(value).padStart(2, '0')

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

export const daysIn = (month: string) => {
  const [year, number] = month.split('-').map(Number)
  return new Date(Date.UTC(year, number, 0)).getUTCDate()
}

// A date with this day of the month, in the first month from `month` on that has it.
export function nextDateWithDay(month: string, day: number): string {
  while (daysIn(month) < day) month = addMonths(month, 1)
  return `${month}-${pad(day)}`
}

// The first due date of a monthly rule, as the API computes it: in a shorter month, the last day.
export function firstDueDate(day: number, start: string): string {
  const dueIn = (month: string) => `${month}-${pad(Math.min(day, daysIn(month)))}`
  const month = start.slice(0, 7)
  return dueIn(month) >= start ? dueIn(month) : dueIn(addMonths(month, 1))
}

export function formatDate(date: string): string {
  const [year, month, day] = date.split('-')
  return `${day}/${month}/${year}`
}

// Reads "05/12/2026" as "2026-12-05". Null when it is not a whole, real date.
export function parseDate(text: string): string | null {
  const match = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(text.trim())
  if (!match) return null
  const [day, month] = [Number(match[1]), Number(match[2])]
  const yearMonth = `${match[3]}-${pad(month)}`
  if (!MONTH.test(yearMonth) || day < 1 || day > daysIn(yearMonth)) return null
  return `${yearMonth}-${pad(day)}`
}

// Adds the slashes to a date typed from the start. A typed slash completes a one-digit day or month.
export function maskDate(text: string): string {
  const padded = text.replace(/^(\d)\//, '0$1/').replace(/^(\d\d\/)(\d)\//, '$10$2/')
  const digits = padded.replace(/\D/g, '').slice(0, 8)
  const parts = [digits.slice(0, 2), digits.slice(2, 4), digits.slice(4)].filter(Boolean)
  const slashTyped = padded.endsWith('/') && (digits.length === 2 || digits.length === 4)
  return parts.join('/') + (slashTyped ? '/' : '')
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

// "jan/2027", also the labels of the chart's x axis.
export function formatShortMonth(month: string): string {
  const [year, number] = month.split('-').map(Number)
  const name = new Intl.DateTimeFormat('pt-BR', { month: 'short', timeZone: 'UTC' }).format(
    new Date(Date.UTC(year, number - 1, 1)),
  )
  return `${name.replace('.', '')}/${year}`
}
