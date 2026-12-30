import { Button } from '@/components/ui/button'
import { useRestoreFocus } from './useRestoreFocus'

export type Reload = { onReload: () => void; pending?: boolean; failure?: string }

// For a save refused because the record changed elsewhere. What was typed stays until the reload is asked for.
export function StaleVersionNotice({ message, onReload, pending = false, failure }: Reload & { message: string }) {
  const { ref, remember } = useRestoreFocus<HTMLButtonElement>(pending)
  return (
    <div className="flex flex-col items-start gap-2">
      <p role="alert" className="text-red-700">{message}</p>
      {failure && <p role="alert" className="text-red-700">{failure}</p>}
      <Button
        ref={ref}
        type="button"
        variant="outline"
        size="sm"
        disabled={pending}
        onClick={() => {
          remember()
          onReload()
        }}
      >
        Carregar a versão atual
      </Button>
    </div>
  )
}
