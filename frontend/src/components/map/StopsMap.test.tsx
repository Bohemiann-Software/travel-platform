import { useState, type ReactNode } from 'react'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { StopsMap, type Stop } from './StopsMap'

// the real map needs WebGL; the test only needs the tags on the legs
vi.mock('./RouteMap', () => ({
  RouteMap: function RouteMapMock({
    legs = [],
    onLegClick,
    overlay,
    onExpandedChange,
  }: {
    legs?: { id: string; label: string }[]
    onLegClick?: (id: string) => void
    overlay?: ReactNode
    onExpandedChange?: (expanded: boolean) => void
  }) {
    // like the real map, the overlay is only there while the map is open big
    const [big, setBig] = useState(false)
    return (
      <div>
        <button
          type="button"
          onClick={() => {
            setBig(true)
            onExpandedChange?.(true)
          }}
        >
          Open big
        </button>
        <div data-testid="overlay">{big ? overlay : null}</div>
        {legs.map((leg) => (
          <button key={leg.id} type="button" onClick={() => onLegClick?.(leg.id)}>
            {leg.label}
          </button>
        ))}
      </div>
    )
  },
}))

const STOPS: Stop[] = [
  { id: 'a', name: 'Hotel', lat: 41.0, lon: 28.97, number: 1 },
  { id: 'b', name: 'Restaurant', lat: 41.01, lon: 28.98, number: 2 },
]

function routeResponse() {
  return new Response(
    JSON.stringify({
      code: 'Ok',
      routes: [{ distance: 1500, duration: 1020, geometry: { coordinates: [[28.97, 41.0], [28.98, 41.01]] } }],
    }),
    { status: 200, headers: { 'Content-Type': 'application/json' } },
  )
}

describe('StopsMap', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('tags the way between two stops with an estimate and asks for no route yet', () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)

    render(<StopsMap stops={STOPS} description="map" />)

    expect(screen.getByRole('button', { name: /km · about \d+ min/ })).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('loads the road route when the tag is clicked and offers the Google Maps link', async () => {
    const fetchMock = vi.fn().mockImplementation(() => Promise.resolve(routeResponse()))
    vi.stubGlobal('fetch', fetchMock)
    const user = userEvent.setup()

    render(<StopsMap stops={STOPS} description="map" />)
    await user.click(screen.getByRole('button', { name: /km · about/ }))

    await waitFor(() => expect(screen.getByRole('button', { name: '17 min · 1.5 km' })).toBeInTheDocument())
    expect(String(fetchMock.mock.calls[0][0])).toContain('routed-foot')
    expect(screen.getByRole('link', { name: /Google Maps/ })).toHaveAttribute(
      'href',
      expect.stringContaining('travelmode=walking'),
    )

    await user.click(screen.getByRole('button', { name: 'Drive' }))
    await waitFor(() => expect(String(fetchMock.mock.calls[1][0])).toContain('routed-car'))

    await user.click(screen.getByRole('button', { name: 'Public transport' }))
    expect(screen.getByRole('link', { name: /Google Maps/ })).toHaveAttribute(
      'href',
      expect.stringContaining('travelmode=transit'),
    )
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('moves the choice of how to get there onto the map while it is open big', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(() => Promise.resolve(routeResponse())))
    const user = userEvent.setup()
    render(<StopsMap stops={STOPS} description="map" />)

    await user.click(screen.getByRole('button', { name: /km · about \d+ min/ }))
    expect(within(screen.getByTestId('overlay')).queryByRole('group', { name: 'How to get there' })).toBeNull()
    expect(screen.getAllByRole('group', { name: 'How to get there' })).toHaveLength(1)

    await user.click(screen.getByRole('button', { name: 'Open big' }))
    // one panel only: on the big map, not below it
    expect(screen.getAllByRole('group', { name: 'How to get there' })).toHaveLength(1)
    const modes = within(screen.getByTestId('overlay')).getByRole('group', { name: 'How to get there' })
    await user.click(within(modes).getByRole('button', { name: 'Public transport' }))
    expect(within(modes).getByRole('button', { name: 'Public transport' })).toHaveAttribute('aria-pressed', 'true')
  })
})
