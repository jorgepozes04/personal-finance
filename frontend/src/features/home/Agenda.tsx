import { Link } from 'react-router'
import type { AgendaItem } from '../../api/dashboard'
import { formatDate } from '../../lib/dates'
import { formatAmount } from '../../lib/money'
import { Section } from './Section'
import { useAgenda } from './useDashboard'

function pathOf(item: AgendaItem) {
  return item.kind === 'INVOICE' ? `/faturas/${item.id}` : `/lancamentos/${item.id}`
}

function ItemList({ id, title, items, empty }: { id: string; title: string; items: AgendaItem[]; empty: string }) {
  return (
    <section aria-labelledby={id} className="flex flex-col gap-1">
      <h3 id={id} className="font-semibold">{title}</h3>
      {items.length === 0 ? (
        <p className="py-3 text-muted-foreground">{empty}</p>
      ) : (
        <ul className="divide-y">
          {items.map((item) => (
            <li key={`${item.kind}-${item.id}`} className="flex flex-wrap items-center gap-x-4 gap-y-1 py-3">
              <div className="min-w-0 flex-1 basis-48">
                <Link to={pathOf(item)} className="break-words font-medium underline-offset-4 hover:underline">
                  {item.description}
                </Link>
                <p className="text-muted-foreground">{formatDate(item.dueOn)}</p>
              </div>
              <div className="text-right">
                <p className="font-medium">{formatAmount(item.amount)}</p>
                <p className="text-muted-foreground">{item.type === 'INCOME' ? 'Entrada' : 'Saída'}</p>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

// What is late and what falls due soon, whatever the month on screen. A failure here never hides
// the summary.
export function Agenda() {
  const agenda = useAgenda()

  return (
    <Section
      id="agenda"
      title="Vencimentos"
      level="h2"
      titleClassName="text-xl font-semibold"
      query={agenda}
      loading="Carregando vencimentos..."
      failure="Não foi possível carregar os vencimentos."
    >
      {(agenda) => (
        <div className="flex flex-col gap-4">
          <ItemList id="agenda-overdue" title="Atrasados" items={agenda.overdue} empty="Nada atrasado." />
          <ItemList
            id="agenda-upcoming"
            title="Próximos 7 dias"
            items={agenda.upcoming}
            empty="Nada vence nos próximos 7 dias."
          />
          <section
            aria-labelledby="agenda-committed"
            className="flex justify-between gap-2 rounded-lg border bg-white p-4"
          >
            <h3 id="agenda-committed" className="text-muted-foreground font-normal">Comprometido em faturas futuras</h3>
            <p className="font-medium">{formatAmount(agenda.committed)}</p>
          </section>
        </div>
      )}
    </Section>
  )
}
