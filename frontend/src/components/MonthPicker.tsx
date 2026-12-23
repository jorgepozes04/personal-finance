import { Link } from 'react-router'
import { addMonths, formatMonth, isMonth } from '../lib/dates'

type Props = {
  month: string
  // Where the link to another month goes, so each screen keeps its own address.
  pathFor: (month: string) => string
  titleRef?: React.Ref<HTMLHeadingElement>
}

export function MonthPicker({ month, pathFor, titleRef }: Props) {
  const link = 'rounded-md border bg-white px-3 py-1.5 hover:bg-muted'
  const previous = addMonths(month, -1)
  const next = addMonths(month, 1)
  // At the ends of the range, an empty span keeps the title in place.
  return (
    <div className="flex items-center justify-between gap-2">
      {isMonth(previous) ? (
        <Link to={pathFor(previous)} className={link}>
          <span aria-hidden>‹ </span>Mês anterior
        </Link>
      ) : (
        <span />
      )}
      <h2 ref={titleRef} tabIndex={-1} className="text-center text-lg font-semibold first-letter:uppercase">
        {formatMonth(month)}
      </h2>
      {isMonth(next) ? (
        <Link to={pathFor(next)} className={link}>
          Próximo mês<span aria-hidden> ›</span>
        </Link>
      ) : (
        <span />
      )}
    </div>
  )
}
