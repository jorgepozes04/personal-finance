import { useSearchParams } from 'react-router'
import { MonthPicker } from '../../components/MonthPicker'
import { currentMonth, isMonth } from '../../lib/dates'
import { useSession } from '../auth/useSession'
import { Agenda } from './Agenda'
import { MonthSummary } from './MonthSummary'

const pathFor = (month: string) => `/?mes=${month}`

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
    </div>
  )
}
