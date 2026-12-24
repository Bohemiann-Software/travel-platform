import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { RouteMap } from './RouteMap'

const PINS = [{ id: 'a', lat: 41, lon: 29, label: 'Istanbul' }]

describe('RouteMap', () => {
  it('opens the map big and shrinks it back with the button or Escape', async () => {
    const user = userEvent.setup()
    const { container } = render(<RouteMap pins={PINS} description="Map of Istanbul" />)
    const frame = container.querySelector('.route-map-frame') as HTMLElement

    await user.click(screen.getByRole('button', { name: 'Expand map' }))
    expect(frame).toHaveClass('route-map-frame--expanded')

    await user.click(screen.getByRole('button', { name: 'Shrink map' }))
    expect(frame).not.toHaveClass('route-map-frame--expanded')

    await user.click(screen.getByRole('button', { name: 'Expand map' }))
    await user.keyboard('{Escape}')
    expect(frame).not.toHaveClass('route-map-frame--expanded')
    expect(screen.getByRole('button', { name: 'Expand map' })).toBeInTheDocument()
  })

  it('has no button when there is nothing to show', () => {
    render(<RouteMap pins={[]} description="Empty map" />)
    expect(screen.queryByRole('button', { name: 'Expand map' })).toBeNull()
  })
})
