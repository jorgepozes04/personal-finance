import { Button } from '@/components/ui/button'
import type { Summary } from '../../api/dashboard'
import { formatAmount } from '../../lib/money'
import { useSummary } from './useDashboard'

const TILES = [
  { key: 'income', title: 'Entradas' },
  { key: 'expense', title: 'Saídas' },
  { key: 'result', title: 'Resultado' },
] as const satisfies readonly { key: keyof Summary; title: string }[]

// The three indicators of the month. A failure here never hides the agenda.
export function MonthSummary({ month }: { month: string }) {
  const { data: summary, isPending, refetch } = useSummary(month)

  if (isPending) return <p role="status">Carregando resumo...</p>
  if (!summary) {
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">Não foi possível carregar o resumo do mês.</p>
        <Button onClick={() => void refetch()}>Tentar novamente</Button>
      </div>
    )
  }

  return (
    <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
      {TILES.map(({ key, title }) => (
        <section key={key} aria-labelledby={`summary-${key}`} className="rounded-lg border bg-white p-4">
          <h3 id={`summary-${key}`} className="font-semibold">{title}</h3>
          <dl className="mt-2 flex flex-col gap-1">
            <div className="flex justify-between gap-2">
              <dt className="text-muted-foreground">Realizado</dt>
              <dd className="font-medium">{formatAmount(summary[key].realized)}</dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-muted-foreground">Previsto</dt>
              <dd>{formatAmount(summary[key].expected)}</dd>
            </div>
          </dl>
        </section>
      ))}
    </div>
  )
}
