import { getHealth } from '../../api/health'
import { useAsync } from '../../hooks/useAsync'

/**
 * Small fixed corner indicator reporting whether the backend API is healthy.
 * Shows a green dot when the health endpoint responds with UP, a red dot when
 * unreachable or not UP, and reveals the status text on hover or focus.
 */
export function BackendStatus() {
  const health = useAsync(getHealth, [])

  const isHealthy = !health.loading && !health.error && health.data?.status?.toUpperCase() === 'UP'
  const state = health.loading ? 'checking' : isHealthy ? 'healthy' : 'unhealthy'
  const label =
    state === 'checking'
      ? 'Checking backend status'
      : state === 'healthy'
        ? 'Backend healthy'
        : 'Backend unhealthy'

  return (
    <div
      className={`backend-status backend-status--${state}`}
      role="status"
      aria-label={label}
      tabIndex={0}
    >
      <span className="backend-status__dot" aria-hidden="true" />
      <span className="backend-status__tooltip" role="tooltip">
        {label}
      </span>
    </div>
  )
}
