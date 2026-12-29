import { act, cleanup, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useReload } from './useReload'

afterEach(cleanup)

const FAILURE = 'Não carregou.'

function setup() {
  let answer!: (result: { isSuccess: boolean }) => void
  const refetch = vi.fn(() => new Promise<{ isSuccess: boolean }>((resolve) => (answer = resolve)))
  const { result } = renderHook(() => useReload(refetch, FAILURE))
  const start = () => act(() => result.current.notice.onReload())
  const finish = (isSuccess: boolean) => act(async () => answer({ isSuccess }))
  return { result, start, finish }
}

describe('useReload', () => {
  it('is pending until the data arrives, then counts the reload', async () => {
    const { result, start, finish } = setup()

    start()
    expect(result.current.notice.pending).toBe(true)
    expect(result.current.reloads).toBe(0)
    await finish(true)

    expect(result.current.notice.pending).toBe(false)
    expect(result.current.notice.failure).toBeUndefined()
    expect(result.current.reloads).toBe(1)
  })

  it('reports a failure without counting it, until the next attempt or a reset', async () => {
    const { result, start, finish } = setup()

    start()
    await finish(false)
    expect(result.current.notice.failure).toBe(FAILURE)
    expect(result.current.notice.pending).toBe(false)
    expect(result.current.reloads).toBe(0)

    start()
    expect(result.current.notice.failure).toBeUndefined()
    await finish(false)
    act(() => result.current.reset())

    expect(result.current.notice.failure).toBeUndefined()
  })
})
