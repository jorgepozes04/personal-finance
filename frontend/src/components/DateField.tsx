import { useRef, type ChangeEvent } from 'react'
import { formatDate, maskDate, parseDate } from '../lib/dates'
import { FormField } from './FormField'

type Props = {
  label: string
  name: string
  // As the API sends it ("2026-12-05"), like `max`, which only limits the calendar.
  date?: string
  max?: string
  hint?: string
  error?: string
  // Gets the date as the API expects it, or '' while it is incomplete or invalid.
  onEdit: (date: string) => void
}

// The browser writes a native date field in its own language, so this one is a text field and
// only the calendar is native.
export function DateField({ label, name, date, max, hint, error, onEdit }: Props) {
  const text = useRef<HTMLInputElement>(null)
  const picker = useRef<HTMLInputElement>(null)

  function handleChange(event: ChangeEvent<HTMLInputElement>) {
    const input = event.currentTarget
    const deleting = (event.nativeEvent as InputEvent).inputType?.startsWith('delete')
    // In the middle of the text the slashes are already there, and digits must not move between parts.
    if (!deleting && input.selectionStart === input.value.length) {
      const masked = maskDate(input.value)
      if (masked !== input.value) input.value = masked
    }
    onEdit(parseDate(input.value) ?? '')
  }

  function openPicker() {
    if (!text.current || !picker.current) return
    picker.current.value = parseDate(text.current.value) ?? ''
    picker.current.showPicker()
  }

  function handlePick(event: ChangeEvent<HTMLInputElement>) {
    const chosen = event.currentTarget.value
    if (text.current) text.current.value = chosen && formatDate(chosen)
    onEdit(chosen)
  }

  return (
    <FormField
      ref={text}
      label={label}
      name={name}
      type="text"
      inputMode="numeric"
      autoComplete="off"
      placeholder="dd/mm/aaaa"
      maxLength={10}
      className="pr-10"
      hint={hint}
      defaultValue={date && formatDate(date)}
      error={error}
      onChange={handleChange}
      action={
        <>
          {/* Invisible, but in place: the calendar opens next to it. */}
          <input
            ref={picker}
            type="date"
            max={max}
            tabIndex={-1}
            aria-hidden="true"
            onChange={handlePick}
            className="pointer-events-none absolute inset-0 size-full opacity-0"
          />
          <button
            type="button"
            aria-label={`Abrir calendário: ${label}`}
            onClick={openPicker}
            className="absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-md outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true" className="size-4">
              <rect x="3" y="5" width="18" height="16" rx="2" />
              <path d="M3 10h18M8 3v4M16 3v4" />
            </svg>
          </button>
        </>
      }
    />
  )
}
