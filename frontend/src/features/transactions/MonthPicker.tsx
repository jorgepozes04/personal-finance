import { Link } from 'react-router'
import { addMonths, formatMonth } from '../../lib/dates'
import { monthPath } from './paths'

type Props = { month: string; titleRef?: React.Ref<HTMLHeadingElement> }

export function MonthPicker({ month, titleRef }: Props) {
  const link = 'rounded-md border bg-white px-3 py-1.5 hover:bg-muted'
  return (
    <div className="flex items-center justify-between gap-2">
      <Link to={monthPath(addMonths(month, -1))} className={link}>
        <span aria-hidden>‹ </span>Mês anterior
      </Link>
      <h2 ref={titleRef} tabIndex={-1} className="text-center text-lg font-semibold first-letter:uppercase">
        {formatMonth(month)}
      </h2>
      <Link to={monthPath(addMonths(month, 1))} className={link}>
        Próximo mês<span aria-hidden> ›</span>
      </Link>
    </div>
  )
}
