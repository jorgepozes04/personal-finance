import { useMutation, useQueryClient } from '@tanstack/react-query'
import { NavLink, Outlet, useOutletContext } from 'react-router'
import { Button } from '@/components/ui/button'
import { logout } from '../api/auth'
import type { RequireAuthContext } from '../features/auth/RequireAuth'
import { useSession } from '../features/auth/useSession'
import { endSession, isUnauthorized } from '../queryClient'

export function AppLayout() {
  const queryClient = useQueryClient()
  const { data: user } = useSession()
  const { setLoggingOut } = useOutletContext<RequireAuthContext>()
  const leave = useMutation({
    mutationFn: logout,
    // Set before the request, so RequireAuth already knows when the session ends.
    onMutate: () => setLoggingOut(true),
    onSuccess: () => endSession(queryClient),
    onError: (error) => {
      // On 401 the session has ended anyway, so this is still a logout.
      if (!isUnauthorized(error)) setLoggingOut(false)
    },
  })

  return (
    <div className="min-h-screen bg-stone-50 text-stone-900">
      <header className="border-b bg-white">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center gap-x-6 gap-y-2 px-4 py-3">
          <p className="font-semibold">Personal Finance</p>
          <nav aria-label="Principal">
            <NavLink to="/" end className="underline-offset-4 hover:underline aria-[current=page]:font-medium">
              Início
            </NavLink>
          </nav>
          <div className="ml-auto flex min-w-0 items-center gap-3">
            <span className="truncate">{user?.name}</span>
            <Button variant="outline" size="sm" disabled={leave.isPending} onClick={() => leave.mutate()}>
              Sair
            </Button>
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-5xl p-4">
        {leave.isError && (
          <p role="alert" className="mb-4 text-red-700">Não foi possível sair. Tente novamente.</p>
        )}
        <Outlet />
      </main>
    </div>
  )
}
