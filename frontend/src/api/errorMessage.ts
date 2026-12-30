import { ApiError, isUncertainWrite } from './client'

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError && error.detail) return error.detail
  if (isUncertainWrite(error)) {
    return 'Não foi possível confirmar se a alteração foi salva. Confira a lista antes de tentar de novo.'
  }
  return 'Não foi possível concluir. Tente novamente.'
}

// What to show in role="alert" so that no error is silent: everything except the messages
// the form shows beside its own fields.
export function generalError(error: unknown, renderedFields: string[]): string | undefined {
  if (!error) return undefined
  if (!(error instanceof ApiError)) return errorMessage(error)
  const hidden = Object.entries(error.fieldErrors)
    .filter(([field]) => !renderedFields.includes(field))
    .map(([, message]) => message)
  if (hidden.length > 0) return hidden.join(' ')
  if (Object.keys(error.fieldErrors).length > 0) return undefined
  return errorMessage(error)
}
