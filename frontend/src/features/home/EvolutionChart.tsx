import { Bar, BarChart, CartesianGrid, Legend, Tooltip, XAxis, YAxis, type TooltipContentProps } from 'recharts'
import type { EvolutionMonth } from '../../api/dashboard'
import { formatShortMonth } from '../../lib/dates'
import { formatAmount } from '../../lib/money'

const INCOME_COLOR = '#257de0'
const EXPENSE_COLOR = '#f47230'

const compact = new Intl.NumberFormat('pt-BR', { notation: 'compact' })

// What Recharts draws. The amounts are numbers only for the bar lengths (ADR 0008); `original`
// keeps the API's strings for every text.
type Point = { label: string; income: number; expense: number; original: EvolutionMonth }

function toPoint(month: EvolutionMonth): Point {
  // Number() only to draw, ADR 0008.
  return { label: formatShortMonth(month.month), income: Number(month.income), expense: Number(month.expense), original: month }
}

// The color only marks the series in a swatch; the text stays in the normal color.
function TooltipRow({ color, label, value }: { color: string; label: string; value: string }) {
  return (
    <p className="flex items-center gap-2">
      <span aria-hidden="true" className="size-3 shrink-0 rounded-sm" style={{ backgroundColor: color }} />
      {label}: {formatAmount(value)}
    </p>
  )
}

function ChartTooltip({ active, payload }: TooltipContentProps) {
  if (!active || !payload?.length) return null
  const { label, original } = payload[0].payload as Point
  return (
    <div className="rounded-md border bg-white p-2 shadow-sm">
      <p className="font-medium">{label}</p>
      <TooltipRow color={INCOME_COLOR} label="Entradas" value={original.income} />
      <TooltipRow color={EXPENSE_COLOR} label="Saídas" value={original.expense} />
    </div>
  )
}

// The drawing is hidden from assistive technology: the table under it says the same, and it is
// also what shows the numbers where the orange bars are too pale to read.
export function EvolutionChart({ months }: { months: EvolutionMonth[] }) {
  return (
    <div className="flex flex-col gap-2">
      <div aria-hidden="true">
        <BarChart
          responsive
          data={months.map(toPoint)}
          barGap={2}
          accessibilityLayer={false}
          style={{ width: '100%', height: 240 }}
        >
          <CartesianGrid vertical={false} stroke="#e5e7eb" />
          <XAxis dataKey="label" tickLine={false} axisLine={false} />
          <YAxis width={48} tickLine={false} axisLine={false} tickFormatter={(value: number) => compact.format(value)} />
          <Tooltip content={ChartTooltip} />
          <Legend />
          <Bar dataKey="income" name="Entradas" fill={INCOME_COLOR} radius={[4, 4, 0, 0]} isAnimationActive={false} />
          <Bar dataKey="expense" name="Saídas" fill={EXPENSE_COLOR} radius={[4, 4, 0, 0]} isAnimationActive={false} />
        </BarChart>
      </div>
      <details>
        <summary className="cursor-pointer text-muted-foreground">Ver tabela</summary>
        <div className="overflow-x-auto">
          <table className="w-full text-left">
            <caption className="sr-only">Últimos 12 meses</caption>
            <thead>
              <tr>
                <th scope="col" className="py-2 font-semibold">Mês</th>
                <th scope="col" className="py-2 text-right font-semibold">Entradas</th>
                <th scope="col" className="py-2 text-right font-semibold">Saídas</th>
                <th scope="col" className="py-2 text-right font-semibold">Resultado</th>
              </tr>
            </thead>
            <tbody className="divide-y">
              {months.map((month) => (
                <tr key={month.month}>
                  <td className="py-2">{formatShortMonth(month.month)}</td>
                  <td className="py-2 text-right">{formatAmount(month.income)}</td>
                  <td className="py-2 text-right">{formatAmount(month.expense)}</td>
                  <td className="py-2 text-right font-medium">{formatAmount(month.result)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </div>
  )
}
