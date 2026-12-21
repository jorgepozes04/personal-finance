import { useRef } from 'react'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import type { RecurringRule } from '../../api/recurringRules'
import { RefreshError } from '../../components/RefreshError'
import { formatPeriod, today } from '../../lib/dates'
import { formatAmount } from '../../lib/money'
import { useRecurringRules } from './useRecurringRules'

function RuleList({ rules }: { rules: RecurringRule[] }) {
  return (
    <ul className="divide-y">
      {rules.map((rule) => (
        <li key={rule.id} className="flex flex-wrap items-center gap-x-4 gap-y-2 py-3">
          <div className="min-w-0 flex-1 basis-48">
            <Link to={`/fixos/${rule.id}`} className="break-words font-medium underline-offset-4 hover:underline">
              {rule.description}
            </Link>
            <p className="break-words text-muted-foreground">
              <span>{rule.category.type === 'INCOME' ? 'Entrada' : 'Saída'}</span> · <span>{rule.category.name}</span>
            </p>
          </div>
          <div className="text-right">
            <p className="font-medium">{formatAmount(rule.amount)}</p>
            <p className="text-muted-foreground">Todo dia {rule.dayOfMonth}</p>
          </div>
          <p className="basis-full text-muted-foreground">{formatPeriod(rule.startsOn, rule.endsOn)}</p>
        </li>
      ))}
    </ul>
  )
}

export function RecurringRulesPage() {
  const { data: rules, isPending, isRefetchError, refetch } = useRecurringRules()
  const title = useRef<HTMLHeadingElement>(null)

  let content
  if (isPending) {
    content = <p role="status">Carregando...</p>
  } else if (!rules) {
    content = (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">Não foi possível carregar os lançamentos fixos.</p>
        <Button onClick={() => void refetch()}>Tentar novamente</Button>
      </div>
    )
  } else if (rules.length === 0) {
    content = <p className="py-3 text-muted-foreground">Nenhum lançamento fixo.</p>
  } else {
    const now = today()
    const hasEnded = (rule: RecurringRule) => rule.endsOn !== null && rule.endsOn < now
    const current = rules.filter((rule) => !hasEnded(rule))
    const ended = rules.filter(hasEnded)
    content = (
      <>
        {current.length === 0 ? (
          <p className="py-3 text-muted-foreground">Nenhum fixo em andamento.</p>
        ) : (
          <RuleList rules={current} />
        )}
        {ended.length > 0 && (
          <section aria-label="Encerrados">
            <details>
              <summary className="cursor-pointer text-lg font-semibold">Encerrados ({ended.length})</summary>
              <RuleList rules={ended} />
            </details>
          </section>
        )}
      </>
    )
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 ref={title} tabIndex={-1} className="text-2xl font-semibold">Fixos</h1>
        <Link
          to="/fixos/novo"
          className="inline-flex h-9 items-center rounded-md bg-primary px-3 text-sm font-medium text-primary-foreground hover:bg-primary/80"
        >
          Novo fixo
        </Link>
      </div>
      {isRefetchError && <RefreshError onRetry={() => void refetch()} focusAfter={title} />}
      {content}
    </div>
  )
}
