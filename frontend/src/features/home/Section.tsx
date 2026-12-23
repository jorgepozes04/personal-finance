import { useRef, type ReactNode } from 'react'
import { Button } from '@/components/ui/button'
import { RefreshError } from '../../components/RefreshError'

type Props<T> = {
  id: string
  title: string
  // h2 for a part of its own, h3 for a part of the month on screen (under the month's h2).
  level?: 'h2' | 'h3'
  titleClassName?: string
  note?: string
  query: { data: T | undefined; isPending: boolean; isRefetchError: boolean; refetch: () => unknown }
  loading: string
  failure: string
  children: (data: T) => ReactNode
}

// A titled part of the home page with its own loading, failure and failed refresh, so one failing
// never hides the others.
export function Section<T>({
  id,
  title,
  level: Heading = 'h3',
  titleClassName = 'font-semibold',
  note,
  query,
  loading,
  failure,
  children,
}: Props<T>) {
  const { data, isPending, isRefetchError, refetch } = query
  const heading = useRef<HTMLHeadingElement>(null)
  return (
    <section aria-labelledby={id} className="flex flex-col gap-2">
      <Heading id={id} ref={heading} tabIndex={-1} className={titleClassName}>{title}</Heading>
      {note && <p className="text-muted-foreground">{note}</p>}
      {isRefetchError && <RefreshError onRetry={() => void refetch()} focusAfter={heading} />}
      {isPending ? (
        <p role="status">{loading}</p>
      ) : !data ? (
        <div className="flex flex-col items-start gap-4">
          <p role="alert">{failure}</p>
          <Button onClick={() => void refetch()}>Tentar novamente</Button>
        </div>
      ) : (
        children(data)
      )}
    </section>
  )
}
