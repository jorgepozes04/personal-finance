export const INVALID_AMOUNT = 'Informe um valor válido, como 1.234,56.'

const WITH_COMMA = /^(?:[1-9]\d{0,2}(?:\.\d{3})+|\d+),(\d{1,2})$/
const THOUSANDS = /^[1-9]\d{0,2}(?:\.\d{3})+$/
const WITH_DOT = /^\d+\.\d{1,2}$/
const WHOLE = /^\d+$/

// The amount as the API wants it ("1234.56"), or null when the text is ambiguous or not an
// amount. Never goes through a number, so no digit can be lost.
export function parseAmount(text: string): string | null {
  const clean = text.replace(/^\s*R\$/, '').trim()
  let amount: string
  if (WITH_COMMA.test(clean)) amount = clean.replaceAll('.', '').replace(',', '.')
  else if (THOUSANDS.test(clean)) amount = clean.replaceAll('.', '')
  else if (WHOLE.test(clean) || WITH_DOT.test(clean)) amount = clean
  else return null
  return amount.replace(/^0+(?=\d)/, '')
}

const currency = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })

// Intl reads the string itself, so large amounts keep every digit.
export function formatAmount(amount: string): string {
  return currency.format(amount as `${number}`)
}

// Up to 9.999.999.999,99, the largest amount the API accepts.
export const MAX_AMOUNT_DIGITS = 12

// Reads only the digits, the last two being the cents, and adds the separators. Digits beyond
// the limit are dropped, and a text without an amount is empty.
export function maskAmount(text: string): string {
  const digits = text.replace(/\D/g, '').replace(/^0+/, '').slice(0, MAX_AMOUNT_DIGITS)
  if (digits === '') return ''
  const padded = digits.padStart(3, '0')
  return `${padded.slice(0, -2).replace(/\B(?=(\d{3})+$)/g, '.')},${padded.slice(-2)}`
}

export function toAmountInput(amount: string): string {
  const [whole, cents = ''] = amount.split('.')
  return `${whole.replace(/\B(?=(\d{3})+$)/g, '.')},${cents.padEnd(2, '0')}`
}
