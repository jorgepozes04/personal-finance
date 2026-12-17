import { useSession } from '../auth/useSession'

export function HomePage() {
  const { data: user } = useSession()

  return <h1 className="text-2xl font-semibold break-words">Olá, {user?.name}</h1>
}
