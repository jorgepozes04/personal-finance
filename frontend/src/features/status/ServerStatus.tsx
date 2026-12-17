import { useQuery } from '@tanstack/react-query'
import { fetchHealth } from '../../api/health'

const REFRESH_INTERVAL_MS = 10_000

export function ServerStatus() {
  const { data: online, isPending, isError } = useQuery({
    queryKey: ['health'],
    queryFn: fetchHealth,
    retry: false,
    refetchInterval: REFRESH_INTERVAL_MS,
  })

  if (isPending) {
    return <p role="status" className="text-stone-600">Verificando servidor...</p>
  }

  if (isError || !online) {
    return <p role="status" className="font-medium text-red-700">Servidor indisponível</p>
  }

  return <p role="status" className="font-medium text-emerald-800">Servidor online</p>
}
