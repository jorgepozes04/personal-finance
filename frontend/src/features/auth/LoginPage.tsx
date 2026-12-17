import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { SubmitEvent } from 'react'
import { Link, useLocation } from 'react-router'
import { Button } from '@/components/ui/button'
import { ApiError } from '../../api/client'
import { readAuthState, type AuthLocationState } from './authLocation'
import { errorMessage } from '../../api/errorMessage'
import { FormField } from '../../components/FormField'
import { startSession } from './startSession'

function loginErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.status === 401) return 'E-mail ou senha incorretos.'
  return errorMessage(error)
}

export function LoginPage() {
  const queryClient = useQueryClient()
  const { from, accountCreated } = readAuthState(useLocation())
  const registerState: AuthLocationState = { from }
  const login = useMutation({
    mutationFn: (credentials: { email: string; password: string }) =>
      startSession(queryClient, credentials),
  })

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    login.mutate({ email: String(form.get('email')), password: String(form.get('password')) })
  }

  return (
    <form noValidate onSubmit={handleSubmit} className="flex flex-col gap-4">
      <h1 className="text-xl font-semibold">Entrar</h1>
      {accountCreated && !login.isError && <p role="status">Conta criada. Entre para continuar.</p>}
      {login.isError && <p role="alert" className="text-red-700">{loginErrorMessage(login.error)}</p>}
      <FormField label="E-mail" name="email" type="email" autoComplete="email" />
      <FormField label="Senha" name="password" type="password" autoComplete="current-password" />
      <Button type="submit" disabled={login.isPending}>Entrar</Button>
      <p>
        Ainda não tem conta?{' '}
        <Link to="/cadastro" state={registerState} className="font-medium underline">Criar conta</Link>
      </p>
    </form>
  )
}
