import type { ReactNode } from 'react'
import { useSearchParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { MonthPicker } from '../../components/MonthPicker'
import { currentMonth, isMonth } from '../../lib/dates'
import { useSession } from '../auth/useSession'
import { Agenda } from './Agenda'
import { CategoryExpenses } from './CategoryExpenses'
import { EvolutionChart } from './EvolutionChart'
import { MonthSummary } from './MonthSummary'
import { useCategoryExpenses, useEvolution } from './useDashboard'

const pathFor = (month: string) => `/?mes=${month}`

// A titled part with its own loading and failure, so one failing never hides the others.
function Section<T>({
  id,
  title,
  query,
  loading,
  failure,
  children,
}: {
  id: string
  title: string
  query: { data: T | undefined; isPending: boolean; refetch: () => unknown }
  loading: string
  failure: string
  children: (data: T) => ReactNode
}) {
  const { data, isPending, refetch } = query
  return (
    <section aria-labelledby={id} className="flex flex-col gap-2">
      <h3 id={id} className="font-semibold">{title}</h3>
      {isPending ? (
        <p role="status">{loading}</p>
      ) : !data ? (
        <div className="flex flex-col items-start gap-4">
          <p role="alert">{failure}</p>
          <Button onClick={() => void refetch()}>Tentar novamente</Button>
        </div>
      ) : (
        children(data)
      )}
    </section>
  )
}

export function HomePage() {
  const { data: user } = useSession()
  const [params] = useSearchParams()
  const requested = params.get('mes')
  const month = isMonth(requested) ? requested : currentMonth()

  return (
    <div className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold break-words">Olá, {user?.name}</h1>
      <MonthPicker month={month} pathFor={pathFor} />
      <MonthSummary month={month} />
      <Agenda />
      <Section
        id="evolution"
        title="Últimos 12 meses"
        query={useEvolution(month)}
        loading="Carregando os últimos 12 meses..."
        failure="Não foi possível carregar os últimos 12 meses."
      >
        {(months) => <EvolutionChart months={months} />}
      </Section>
      <Section
        id="categories"
        title="Despesas por categoria"
        query={useCategoryExpenses(month)}
        loading="Carregando as despesas por categoria..."
        failure="Não foi possível carregar as despesas por categoria."
      >
        {(categories) => <CategoryExpenses categories={categories} />}
      </Section>
    </div>
  )
}
