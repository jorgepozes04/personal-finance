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

export function toAmountInput(amount: string): string {
  return amount.replace('.', ',')
}
