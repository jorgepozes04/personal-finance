import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useRef, type SubmitEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { Button } from '@/components/ui/button'
import { register } from '../../api/auth'
import { ApiError } from '../../api/client'
import { readAuthState, type AuthLocationState } from './authLocation'
import { generalError } from '../../api/errorMessage'
import { FormField } from '../../components/FormField'
import { useFocusFirstInvalid } from '../../components/useFocusFirstInvalid'
import { startSession } from './startSession'

export function RegisterPage() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const { from } = readAuthState(useLocation())
  const loginState: AuthLocationState = { from }

  const registration = useMutation({
    mutationFn: async (input: { name: string; email: string; password: string }) => {
      await register(input)
      try {
        await startSession(queryClient, input)
      } catch {
        // The account exists, so trying to register again would only fail.
        const state: AuthLocationState = { from, accountCreated: true }
        await navigate('/entrar', { replace: true, state })
      }
    },
  })

  const { error } = registration
  const fieldErrors = error instanceof ApiError ? error.fieldErrors : {}
  const alert = generalError(error, ['name', 'email', 'password'])
  const formRef = useRef<HTMLFormElement>(null)
  useFocusFirstInvalid(formRef, error)

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    registration.mutate({
      name: String(form.get('name')),
      email: String(form.get('email')),
      password: String(form.get('password')),
    })
  }

  return (
    <form ref={formRef} noValidate onSubmit={handleSubmit} className="flex flex-col gap-4">
      <h1 className="text-xl font-semibold">Criar conta</h1>
      {alert && <p role="alert" className="text-red-700">{alert}</p>}
      <FormField label="Nome" name="name" autoComplete="name" error={fieldErrors.name} />
      <FormField label="E-mail" name="email" type="email" autoComplete="email" error={fieldErrors.email} />
      <FormField
        label="Senha"
        name="password"
        type="password"
        autoComplete="new-password"
        hint="Mínimo de 8 caracteres"
        error={fieldErrors.password}
      />
      <Button type="submit" disabled={registration.isPending}>Criar conta</Button>
      <p>
        Já tem conta?{' '}
        <Link to="/entrar" state={loginState} className="font-medium underline">Entrar</Link>
      </p>
    </form>
  )
}
