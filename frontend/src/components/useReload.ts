import { useState } from 'react'

// For "Carregar a versão atual". `reloads` goes into the key of the form, so that it is filled again only
// when the current data arrived: a failed reload keeps what was typed and shows `failureMessage`.
export function useReload(refetch: () => Promise<{ isSuccess: boolean }>, failureMessage: string) {
  const [reloads, setReloads] = useState(0)
  const [pending, setPending] = useState(false)
  const [failed, setFailed] = useState(false)

  async function reload() {
    setPending(true)
    setFailed(false)
    const { isSuccess } = await refetch()
    setPending(false)
    if (isSuccess) setReloads((count) => count + 1)
    else setFailed(true)
  }

  return {
    reloads,
    // Forgets a failure, for when another form takes the place of the one that had it.
    reset: () => setFailed(false),
    notice: { onReload: () => void reload(), pending, failure: failed ? failureMessage : undefined },
  }
}
