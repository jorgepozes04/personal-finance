const TIMEOUT_MS = 5_000

export async function fetchHealth(): Promise<boolean> {
  const response = await fetch('/actuator/health', { signal: AbortSignal.timeout(TIMEOUT_MS) })
  if (!response.ok) {
    return false
  }
  const health: { status?: string } = await response.json()
  return health.status === 'UP'
}
