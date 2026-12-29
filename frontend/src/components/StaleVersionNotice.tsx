import { Button } from '@/components/ui/button'

type Props = { message: string; onReload: () => void }

// For a save refused because the record changed elsewhere. What was typed stays until the reload is asked for.
export function StaleVersionNotice({ message, onReload }: Props) {
  return (
    <div className="flex flex-col items-start gap-2">
      <p role="alert" className="text-red-700">{message}</p>
      <Button type="button" variant="outline" size="sm" onClick={onReload}>
        Carregar a versão atual
      </Button>
    </div>
  )
}
