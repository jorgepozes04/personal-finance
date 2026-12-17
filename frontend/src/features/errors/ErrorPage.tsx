import { Button } from '@/components/ui/button'

export function ErrorPage() {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center gap-4 p-6 text-center">
      <h1 className="text-2xl font-semibold">Algo deu errado.</h1>
      <Button onClick={() => window.location.reload()}>Recarregar</Button>
    </main>
  )
}
