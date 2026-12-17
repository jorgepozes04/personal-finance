import { ApiError } from '../../api/client'

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError && error.detail) return error.detail
  return 'Não foi possível concluir. Tente novamente.'
}
