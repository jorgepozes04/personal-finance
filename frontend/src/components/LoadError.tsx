import type { ReactNode } from 'react'
import { Button } from '@/components/ui/button'

type Props = {
  message: string
  // Offers to try again. Without it, give the way out as children.
  onRetry?: () => void
  children?: ReactNode
}

// For a screen, or a part of it, that has nothing to show: the data failed to load or does not exist.
export function LoadError({ message, onRetry, children }: Props) {
  return (
    <div className="flex flex-col items-start gap-4">
      <p role="alert">{message}</p>
      {onRetry && <Button onClick={onRetry}>Tentar novamente</Button>}
      {children}
    </div>
  )
}
