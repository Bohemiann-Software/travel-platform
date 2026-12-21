import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { BackendStatus } from './BackendStatus'

function response(data: unknown, status = 200) {
  return new Response(
    JSON.stringify({ success: status < 400, message: 'Success', data }),
    { status, headers: { 'Content-Type': 'application/json' } },
  )
}

describe('BackendStatus', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('shows a healthy green indicator when the API responds with UP', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        response({ status: 'UP', service: 'travel-platform-backend', version: '1.0.0' }),
      ),
    )

    render(<BackendStatus />)

    const indicator = await screen.findByRole('status', { name: 'Backend healthy' })
    expect(indicator).toHaveClass('backend-status--healthy')
    expect(screen.getByRole('tooltip')).toHaveTextContent('Backend healthy')
  })

  it('shows an unhealthy red indicator when the API is unreachable', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    render(<BackendStatus />)

    const indicator = await screen.findByRole('status', { name: 'Backend unhealthy' })
    expect(indicator).toHaveClass('backend-status--unhealthy')
    expect(screen.getByRole('tooltip')).toHaveTextContent('Backend unhealthy')
  })

  it('shows an unhealthy red indicator when the API reports a non-UP status', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        response({ status: 'DOWN', service: 'travel-platform-backend', version: '1.0.0' }),
      ),
    )

    render(<BackendStatus />)

    const indicator = await screen.findByRole('status', { name: 'Backend unhealthy' })
    expect(indicator).toHaveClass('backend-status--unhealthy')
    expect(screen.getByRole('tooltip')).toHaveTextContent('Backend unhealthy')
  })
})
