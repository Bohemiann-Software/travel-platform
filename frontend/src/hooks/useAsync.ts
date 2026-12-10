import { useCallback, useEffect, useMemo, useState } from 'react'
import { ApiError } from '../api/client'

export interface AsyncState<T> {
  data: T | null
  loading: boolean
  error: string | null
  /** Run the request again (used by the retry button of ErrorMessage). */
  reload: () => void
}

/**
 * Runs an API call and exposes the loading / error / data triple that
 * ResultList and ErrorMessage expect. `deps` works like the dependency array
 * of useEffect: change it and the request runs again. Keep `deps` to values
 * that survive JSON.stringify (strings, numbers, booleans, plain objects),
 * because they are serialized into the request key.
 *
 * Usage:
 *   const { data, loading, error, reload } = useAsync(() => searchHotels(query), [query])
 */
export function useAsync<T>(
  run: () => Promise<T>,
  deps: unknown[] = [],
  options: { enabled?: boolean } = {},
): AsyncState<T> {
  const { enabled = true } = options
  const [reloadToken, setReloadToken] = useState(0)
  const [result, setResult] = useState<{
    key: string | null
    data: T | null
    error: string | null
  }>({ key: null, data: null, error: null })

  const key = useMemo(() => {
    try {
      return `${JSON.stringify(deps)}#${reloadToken}`
    } catch {
      return `unserializable#${reloadToken}`
    }
  }, [deps, reloadToken])

  const reload = useCallback(() => setReloadToken((token) => token + 1), [])

  useEffect(() => {
    if (!enabled) return

    let cancelled = false
    run()
      .then((data) => {
        if (!cancelled) setResult({ key, data, error: null })
      })
      .catch((cause: unknown) => {
        if (cancelled) return
        setResult({
          key,
          data: null,
          error:
            cause instanceof ApiError
              ? cause.message
              : 'Something went wrong while loading this page.',
        })
      })

    return () => {
      cancelled = true
    }
    // `run` is recreated on every render by design, so the request key drives the effect
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, enabled])

  return {
    data: result.data,
    // loading is derived, so no state is written while the effect runs
    loading: enabled && result.key !== key,
    error: result.key === key ? result.error : null,
    reload,
  }
}
