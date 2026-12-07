import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { BOOKING_STATUSES } from '../../api/types'
import { StatusBadge } from './StatusBadge'
import { statusLabel } from './status'

describe('StatusBadge', () => {
  it('renders a readable label for every booking status of the glossary', () => {
    render(
      <ul>
        {BOOKING_STATUSES.map((status) => (
          <li key={status}>
            <StatusBadge domain="booking" value={status} />
          </li>
        ))}
      </ul>,
    )

    expect(screen.getByText('Pending payment')).toBeInTheDocument()
    expect(screen.getByText('Confirmed')).toBeInTheDocument()
    expect(screen.getByText('Completed')).toBeInTheDocument()
    expect(screen.getByText('Cancelled')).toBeInTheDocument()
    expect(screen.getByText('Expired')).toBeInTheDocument()
  })

  it('uses the tone of the status domain so colour is consistent', () => {
    const { container } = render(<StatusBadge domain="payment" value="REFUND_FAILED" />)
    expect(container.querySelector('.badge--danger')).not.toBeNull()
  })

  it('falls back to the muted tone for an unknown value', () => {
    const { container } = render(<StatusBadge domain="review" value="SOMETHING_NEW" />)
    expect(container.querySelector('.badge--muted')).not.toBeNull()
  })

  it('formats the label without changing the glossary value', () => {
    expect(statusLabel('PENDING_PAYMENT')).toBe('Pending payment')
  })
})
