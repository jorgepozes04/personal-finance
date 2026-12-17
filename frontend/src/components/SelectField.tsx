import { useId, type ComponentProps } from 'react'
import { Label } from '@/components/ui/label'

type Props = ComponentProps<'select'> & { label: string; hint?: string; error?: string }

export function SelectField({ label, hint, error, children, ...selectProps }: Props) {
  const id = useId()
  const hintId = `${id}-hint`
  const errorId = `${id}-error`
  const describedBy = [hint && hintId, error && errorId].filter(Boolean).join(' ')

  return (
    <div className="flex flex-col gap-2">
      <Label htmlFor={id}>{label}</Label>
      <select
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy || undefined}
        className="h-9 w-full min-w-0 rounded-md border border-input bg-transparent px-2.5 py-1 text-base shadow-xs outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 aria-invalid:border-destructive aria-invalid:ring-3 aria-invalid:ring-destructive/20 md:text-sm"
        {...selectProps}
      >
        {children}
      </select>
      {hint && <p id={hintId} className="text-muted-foreground">{hint}</p>}
      {error && <p id={errorId} className="text-red-700">{error}</p>}
    </div>
  )
}
