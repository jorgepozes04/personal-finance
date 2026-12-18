import { useLayoutEffect, useRef, type RefObject } from 'react'
import { Button } from '@/components/ui/button'

type Props = {
  onRetry: () => void
  // Receives the focus if the button has it when the warning goes away. It needs tabIndex={-1}
  // and must come before this component and stay on screen as long as it.
  focusAfter: RefObject<HTMLElement | null>
}

// For a screen that still shows its data after a refresh failed.
export function RefreshError({ onRetry, focusAfter }: Props) {
  const retry = useRef<HTMLButtonElement>(null)

  // The cleanup of a layout effect runs while the button is still in the page and focused.
  useLayoutEffect(() => {
    const button = retry.current
    const target = focusAfter.current
    return () => {
      if (button && button === document.activeElement) target?.focus()
    }
  }, [focusAfter])

  return (
    <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
      <p role="alert" className="text-red-700">Não foi possível atualizar. Os dados podem estar desatualizados.</p>
      <Button ref={retry} type="button" variant="outline" size="sm" onClick={onRetry}>
        Tentar novamente
      </Button>
    </div>
  )
}
