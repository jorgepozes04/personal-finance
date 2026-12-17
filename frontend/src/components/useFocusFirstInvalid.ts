import { useEffect, type RefObject } from 'react'
import { ApiError } from '../api/client'

export function useFocusFirstInvalid(formRef: RefObject<HTMLFormElement | null>, error: unknown) {
  useEffect(() => {
    if (!(error instanceof ApiError) || Object.keys(error.fieldErrors).length === 0) return
    formRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
  }, [formRef, error])
}
