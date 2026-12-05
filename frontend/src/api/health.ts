/** Health endpoint (`/api/v1/health`, backend HealthController). */
import { api } from './client'
import type { HealthStatus } from './types'

export function getHealth(): Promise<HealthStatus> {
  return api.get<HealthStatus>('/health', { auth: false })
}
