import { Navigate, Outlet, useLocation } from 'react-router'
import { Card, CardContent } from '@/components/ui/card'
import { ServerStatus } from '../status/ServerStatus'
import { readAuthState } from './authLocation'
import { SessionUnresolved } from './SessionUnresolved'
import { useSession } from './useSession'

export function AuthLayout() {
  const { data: user, isError, refetch } = useSession()
  const location = useLocation()

  if (user === undefined) return <SessionUnresolved failed={isError} onRetry={() => void refetch()} />
  if (user) return <Navigate to={readAuthState(location).from ?? '/'} replace />

  return (
    <main className="flex min-h-screen flex-col items-center justify-center gap-6 bg-stone-50 p-4 text-stone-900">
      <div className="text-center">
        <p className="text-2xl font-semibold">Personal Finance</p>
        <p className="text-stone-600">Controle suas entradas, saídas e faturas em um só lugar.</p>
      </div>
      <Card className="w-full max-w-sm">
        <CardContent>
          <Outlet />
        </CardContent>
      </Card>
      <ServerStatus />
    </main>
  )
}
