import { Button } from '@/components/ui/button'

type Props = { failed: boolean; onRetry: () => void }

export function SessionUnresolved({ failed, onRetry }: Props) {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center gap-4 p-6 text-center">
      {failed ? (
        <>
          <p role="alert">Não foi possível conectar ao servidor.</p>
          <Button onClick={onRetry}>Tentar novamente</Button>
        </>
      ) : (
        <p role="status">Carregando...</p>
      )}
    </main>
  )
}
