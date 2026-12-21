import { useMutation } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Button } from '@/components/ui/button'
import { errorMessage } from '../api/errorMessage'
import { useRestoreFocus } from './useRestoreFocus'

type Props = {
  question: string
  onDelete: () => Promise<unknown>
  onDeleted: () => void
}

export function DeleteSection({ question, onDelete, onDeleted }: Props) {
  const [confirming, setConfirming] = useState(false)
  const remove = useMutation({ mutationFn: onDelete })
  const open = useRef<HTMLButtonElement>(null)
  const cancel = useRef<HTMLButtonElement>(null)
  const { ref: confirm, remember } = useRestoreFocus<HTMLButtonElement>(remove.isPending)

  useEffect(() => {
    if (confirming) cancel.current?.focus()
  }, [confirming])

  function handleCancel() {
    remove.reset()
    setConfirming(false)
    open.current?.focus()
  }

  return (
    <section aria-label="Excluir" className="flex flex-col items-start gap-3 border-t pt-4">
      <Button ref={open} type="button" variant="destructive" onClick={() => setConfirming(true)}>
        Excluir
      </Button>
      {confirming && (
        <div className="flex flex-col gap-3 rounded-lg border p-4">
          <p>{question}</p>
          {remove.isError && <p role="alert" className="text-red-700">{errorMessage(remove.error)}</p>}
          <div className="flex flex-wrap gap-2">
            <Button
              ref={confirm}
              type="button"
              variant="destructive"
              disabled={remove.isPending}
              onClick={() => {
                remember()
                remove.mutate(undefined, { onSuccess: onDeleted })
              }}
            >
              Confirmar exclusão
            </Button>
            <Button ref={cancel} type="button" variant="outline" disabled={remove.isPending} onClick={handleCancel}>
              Cancelar
            </Button>
          </div>
        </div>
      )}
    </section>
  )
}
