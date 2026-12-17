import { useEffect, useRef } from 'react'

// A button that becomes disabled loses the focus in real browsers. Call remember() when it is
// clicked, and the focus returns once the request is over. If success moves the focus elsewhere,
// call it in the mutation's onError instead, which runs before the button is enabled again.
export function useRestoreFocus<T extends HTMLElement>(pending: boolean) {
  const ref = useRef<T>(null)
  const remembered = useRef(false)

  useEffect(() => {
    if (pending || !remembered.current) return
    remembered.current = false
    ref.current?.focus()
  }, [pending])

  return {
    ref,
    remember: () => {
      remembered.current = true
    },
  }
}
