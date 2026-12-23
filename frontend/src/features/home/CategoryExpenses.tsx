import type { CategoryExpense } from '../../api/dashboard'
import { formatAmount } from '../../lib/money'

const BAR_COLOR = '#257de0'

// Ranked bars, longest first as the API sends them. The width is a share of the largest amount,
// the only number made from an amount here (ADR 0008).
export function CategoryExpenses({ categories }: { categories: CategoryExpense[] }) {
  if (categories.length === 0) return <p className="py-3 text-muted-foreground">Nenhuma despesa neste mês.</p>

  // Number() only to draw, ADR 0008.
  const largest = Math.max(...categories.map((category) => Number(category.amount)))

  return (
    <ul aria-label="Despesas por categoria" className="flex flex-col gap-3">
      {categories.map((category) => (
        <li key={category.categoryId} className="flex flex-col gap-1">
          <div className="flex items-center justify-between gap-2">
            <span className="flex min-w-0 items-center gap-2">
              <span
                data-testid="swatch"
                aria-hidden="true"
                className="size-3 shrink-0 rounded-full"
                style={{ backgroundColor: category.color }}
              />
              <span className="break-words">{category.name}</span>
            </span>
            <span className="font-medium">{formatAmount(category.amount)}</span>
          </div>
          <div aria-hidden="true" className="h-2 rounded-full bg-muted">
            <div
              data-testid="bar"
              className="h-2 rounded-full"
              style={{ width: `${largest > 0 ? (Number(category.amount) / largest) * 100 : 0}%`, backgroundColor: BAR_COLOR }}
            />
          </div>
        </li>
      ))}
    </ul>
  )
}
