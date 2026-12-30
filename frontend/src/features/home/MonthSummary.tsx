import type { Summary } from '../../api/dashboard'
import { formatAmount } from '../../lib/money'
import { Section } from './Section'
import { useSummary } from './useDashboard'

const TILES = [
  { key: 'income', title: 'Entradas' },
  { key: 'expense', title: 'Saídas' },
  { key: 'result', title: 'Resultado' },
] as const satisfies readonly { key: keyof Summary; title: string }[]

// The three indicators of the month. A failure here never hides the agenda.
export function MonthSummary({ month }: { month: string }) {
  const summary = useSummary(month)

  return (
    <Section
      id="summary"
      title="Resumo do mês"
      titleClassName="sr-only"
      query={summary}
      loading="Carregando resumo..."
      failure="Não foi possível carregar o resumo do mês."
    >
      {(summary) => (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          {TILES.map(({ key, title }) => (
            <section key={key} aria-labelledby={`summary-${key}`} className="rounded-lg border bg-white p-4">
              <h4 id={`summary-${key}`} className="font-semibold">{title}</h4>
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
      )}
    </Section>
  )
}
