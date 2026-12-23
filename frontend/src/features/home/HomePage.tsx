import { useSearchParams } from 'react-router'
import { MonthPicker } from '../../components/MonthPicker'
import { currentMonth, isMonth } from '../../lib/dates'
import { useSession } from '../auth/useSession'
import { Agenda } from './Agenda'
import { CategoryExpenses } from './CategoryExpenses'
import { EvolutionChart } from './EvolutionChart'
import { MonthSummary } from './MonthSummary'
import { Section } from './Section'
import { useCategoryExpenses, useEvolution } from './useDashboard'

const pathFor = (month: string) => `/?mes=${month}`

const PLANNED_NOTE = 'Valores previstos: tudo o que vence no mês, menos o que foi pulado.'

export function HomePage() {
  const { data: user } = useSession()
  const [params] = useSearchParams()
  const requested = params.get('mes')
  const month = isMonth(requested) ? requested : currentMonth()

  return (
    <div className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold break-words">Olá, {user?.name}</h1>
      <Agenda />
      <MonthPicker month={month} pathFor={pathFor} />
      <MonthSummary month={month} />
      <Section
        id="evolution"
        title="Últimos 12 meses"
        note={PLANNED_NOTE}
        query={useEvolution(month)}
        loading="Carregando os últimos 12 meses..."
        failure="Não foi possível carregar os últimos 12 meses."
      >
        {(months) => <EvolutionChart months={months} />}
      </Section>
      <Section
        id="categories"
        title="Despesas por categoria"
        note={PLANNED_NOTE}
        query={useCategoryExpenses(month)}
        loading="Carregando as despesas por categoria..."
        failure="Não foi possível carregar as despesas por categoria."
      >
        {(categories) => <CategoryExpenses categories={categories} />}
      </Section>
    </div>
  )
}
