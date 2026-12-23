import { useRef } from 'react'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import type { Card } from '../../api/cards'
import { RefreshError } from '../../components/RefreshError'
import { formatAmount } from '../../lib/money'
import { useCards } from './useCards'

function CardList({ cards }: { cards: Card[] }) {
  return (
    <ul className="divide-y">
      {cards.map((card) => (
        <li key={card.id} className="flex flex-wrap items-center gap-x-4 gap-y-2 py-3">
          <div className="min-w-0 flex-1 basis-48">
            <Link to={`/cartoes/${card.id}`} className="break-words font-medium underline-offset-4 hover:underline">
              {card.name}
            </Link>
            <p className="text-muted-foreground">Fecha dia {card.closingDay} · vence dia {card.dueDay}</p>
          </div>
          <div className="text-right">
            <p>Limite {formatAmount(card.limit)}</p>
            <p className="text-muted-foreground">Disponível {formatAmount(card.availableLimit)}</p>
          </div>
          <Link
            to={`/cartoes/${card.id}/editar`}
            aria-label={`Editar ${card.name}`}
            className="underline underline-offset-4"
          >
            Editar
          </Link>
        </li>
      ))}
    </ul>
  )
}

export function CardsPage() {
  const { data: cards, isPending, isRefetchError, refetch } = useCards()
  const title = useRef<HTMLHeadingElement>(null)

  let content
  if (isPending) {
    content = <p role="status">Carregando...</p>
  } else if (!cards) {
    content = (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">Não foi possível carregar os cartões.</p>
        <Button onClick={() => void refetch()}>Tentar novamente</Button>
      </div>
    )
  } else if (cards.length === 0) {
    content = <p className="py-3 text-muted-foreground">Nenhum cartão.</p>
  } else {
    const active = cards.filter((card) => !card.archived)
    const archived = cards.filter((card) => card.archived)
    content = (
      <>
        {active.length === 0 ? (
          <p className="py-3 text-muted-foreground">Nenhum cartão ativo.</p>
        ) : (
          <CardList cards={active} />
        )}
        {archived.length > 0 && (
          <section aria-label="Arquivados">
            <details>
              <summary className="cursor-pointer text-lg font-semibold">Arquivados ({archived.length})</summary>
              <CardList cards={archived} />
            </details>
          </section>
        )}
      </>
    )
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 ref={title} tabIndex={-1} className="text-2xl font-semibold">Cartões</h1>
        <Link
          to="/cartoes/novo"
          className="inline-flex h-9 items-center rounded-md bg-primary px-3 text-sm font-medium text-primary-foreground hover:bg-primary/80"
        >
          Novo cartão
        </Link>
      </div>
      {isRefetchError && <RefreshError onRetry={() => void refetch()} focusAfter={title} />}
      {content}
    </div>
  )
}
