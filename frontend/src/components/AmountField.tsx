import type { ClipboardEvent, FormEvent } from 'react'
import { MAX_AMOUNT_DIGITS, maskAmount, parseAmount, toAmountInput } from '../lib/money'
import { FormField } from './FormField'

type Props = {
  label: string
  name: string
  // As the API sends it ("1234.56").
  amount?: string
  error?: string
  onEdit: () => void
}

const digitsIn = (text: string) => text.replace(/\D/g, '').length

// Where the cursor goes so that the same number of digits stays after it.
function cursorBefore(text: string, digitsAfter: number): number {
  let position = text.length
  for (let left = digitsAfter; left > 0 && position > 0; position--) {
    if (/\d/.test(text[position - 1])) left--
  }
  return position
}

// Formats while typing: the digits fill the amount from the cents, so nobody types separators.
export function AmountField({ label, name, amount, error, onEdit }: Props) {
  function handleInput(event: FormEvent<HTMLInputElement>) {
    const input = event.currentTarget
    const digitsAfter = digitsIn(input.value.slice(input.selectionStart ?? input.value.length))
    const masked = maskAmount(input.value)
    let position = cursorBefore(masked, digitsAfter)
    // Stays next to the digit, or backspace would remove a separator that the mask puts back.
    // Deleting forward is the opposite: it has to pass the separator.
    const forward = (event.nativeEvent as InputEvent).inputType === 'deleteContentForward'
    if (!forward && /\D/.test(masked[position - 1] ?? '')) position--
    input.value = masked
    input.setSelectionRange(position, position)
    onEdit()
  }

  // A pasted text is a whole amount: "1500" means 1.500,00, not 15,00.
  function handlePaste(event: ClipboardEvent<HTMLInputElement>) {
    event.preventDefault()
    const pasted = parseAmount(event.clipboardData.getData('text'))
    if (pasted === null) return
    const text = toAmountInput(pasted)
    if (digitsIn(text) > MAX_AMOUNT_DIGITS) return
    event.currentTarget.value = text
    onEdit()
  }

  return (
    <FormField
      label={label}
      name={name}
      inputMode="numeric"
      autoComplete="off"
      placeholder="0,00"
      hint="Digite só os números: 123456 vira 1.234,56."
      defaultValue={amount && toAmountInput(amount)}
      error={error}
      onInput={handleInput}
      onPaste={handlePaste}
    />
  )
}
