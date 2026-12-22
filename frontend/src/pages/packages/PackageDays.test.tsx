import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { PackageResponse } from '../../api/packages'
import { PackageDays } from './PackageDays'

const pkg = {
  id: 1,
  title: 'Lisbon',
  destination: 'Lisbon',
  durationDays: 3,
  pricePerPerson: 100,
  currency: 'EUR',
  hotels: [
    {
      hotelId: 1,
      name: 'Avenida',
      nights: 2,
      displayOrder: 1,
      description: 'A lovely hotel',
      photoUrls: ['https://x/1.jpg', 'https://x/2.jpg'],
      source: 'liteapi',
      externalId: 'lp1',
    },
  ],
  activities: [{ activityId: 5, name: 'Tram 28', dayNumber: 2, displayOrder: 2, startTime: '12:30' }],
  days: [{ dayNumber: 2, title: 'Old town', body: 'Wear good shoes.' }],
} as PackageResponse

function show() {
  return render(
    <MemoryRouter>
      <PackageDays pkg={pkg} startDate="2027-01-21" travelers={2} />
    </MemoryRouter>,
  )
}

describe('PackageDays', () => {
  it('shows the check-in of the first day with its description, photos and a link to the hotel', () => {
    show()
    expect(screen.getByText('Hotel check-in · Avenida')).toBeInTheDocument()
    expect(screen.getByText('A lovely hotel')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /Show photo/ })).toHaveLength(2)
    const link = screen.getByRole('link', { name: 'Hotel details' })
    expect(link.getAttribute('href')).toContain('/hotels/liteapi/lp1')
    expect(link.getAttribute('href')).toContain('checkIn=2027-01-21')
    expect(link.getAttribute('href')).toContain('checkOut=2027-01-23')
  })

  it('shows the text the admin wrote for a day, and the activity with its time', async () => {
    const user = userEvent.setup()
    show()
    await user.click(screen.getByRole('button', { name: /Day 2/ }))
    expect(screen.getByRole('heading', { name: 'Old town' })).toBeInTheDocument()
    expect(screen.getByText('Wear good shoes.')).toBeInTheDocument()
    const item = screen.getByText('Tram 28').closest('li') as HTMLElement
    expect(within(item).getByText('12:30')).toBeInTheDocument()
  })

  it('shows the saved flight schedule without opening a provider offer', async () => {
    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <PackageDays pkg={{ ...pkg, flights: [{
          offerId: 'expired-offer', origin: 'JFK', destination: 'LIS', airline: 'Airline',
          departureAt: '2027-01-21T08:30:00', arrivalAt: '2027-01-21T20:00:00',
          durationMinutes: 390, stops: 0,
        }] }} startDate="2027-01-21" travelers={2} />
      </MemoryRouter>,
    )
    expect(screen.queryByRole('link', { name: 'Flight details' })).not.toBeInTheDocument()
    const button = screen.getByRole('button', { name: 'Flight details' })
    expect(button).toHaveAttribute('aria-expanded', 'false')
    await user.click(button)
    expect(screen.getByText('2027-01-21 08:30:00')).toBeInTheDocument()
    expect(screen.getByText('2027-01-21 20:00:00')).toBeInTheDocument()
    expect(screen.getByText('6 h 30 min')).toBeInTheDocument()
    expect(screen.getByText('Direct')).toBeInTheDocument()
    expect(screen.getByText(/availability and provider price are not guaranteed/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Hide flight details' }))
    expect(screen.queryByText('2027-01-21 08:30:00')).not.toBeInTheDocument()
  })
})
