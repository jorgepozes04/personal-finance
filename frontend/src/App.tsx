import { ServerStatus } from './features/status/ServerStatus'

export default function App() {
  return (
    <main className="flex min-h-screen flex-col items-center justify-center gap-4 bg-stone-50 p-6 text-center text-stone-900">
      <h1 className="text-3xl font-semibold">Personal Finance</h1>
      <p className="text-stone-600">Controle suas entradas, saídas e faturas em um só lugar.</p>
      <ServerStatus />
    </main>
  )
}
