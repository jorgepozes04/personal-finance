import { Component, lazy, Suspense, useState, type ReactNode } from 'react'
import { Button } from '@/components/ui/button'
import type { EvolutionMonth } from '../../api/dashboard'

// The chart brings Recharts with it, so it is downloaded only when there is something to draw.
const lazyChart = () => lazy(() => import('./EvolutionChart').then((module) => ({ default: module.EvolutionChart })))

// React.lazy keeps a rejected import for good: retrying takes a new one.
let Chart = lazyChart()

class ChartBoundary extends Component<{ onRetry: () => void; children: ReactNode }, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <div className="flex flex-col items-start gap-4">
        <p role="alert">Não foi possível carregar o gráfico.</p>
        <Button onClick={this.props.onRetry}>Tentar novamente</Button>
      </div>
    )
  }
}

export function LazyEvolutionChart({ months }: { months: EvolutionMonth[] }) {
  const [attempt, setAttempt] = useState(0)

  function retry() {
    Chart = lazyChart()
    setAttempt((previous) => previous + 1)
  }

  // A new key also clears the failure the boundary holds. The placeholder is as tall as the drawing.
  return (
    <ChartBoundary key={attempt} onRetry={retry}>
      <Suspense fallback={<div className="h-60" />}>
        <Chart months={months} />
      </Suspense>
    </ChartBoundary>
  )
}
