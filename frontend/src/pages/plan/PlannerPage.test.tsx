import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import { addDays, localToday } from '../../lib/dates'
import { PlannerPage } from './PlannerPage'

vi.mock('../../auth/auth-context', () => ({
  useAuth: () => ({ isAuthenticated: true, user: { id: 7 } }),
}))

function renderPlanner() {
  return render(
    <MemoryRouter>
      <ToastProvider>
        <PlannerPage />
      </ToastProvider>
    </MemoryRouter>,
  )
}

describe('PlannerPage setup date constraints', () => {
  beforeEach(() => {
    window.sessionStorage.clear()
    window.localStorage.clear()
  })

  it('prevents past start dates, requires end date after start date, and clears stale end dates', () => {
    const today = localToday()
    const yesterday = addDays(today, -1)
    const start = addDays(today, 3)
    const end = addDays(today, 6)
    const laterStart = addDays(today, 8)

    renderPlanner()

    const firstDay = screen.getByLabelText(/First day/) as HTMLInputElement
    const lastDay = screen.getByLabelText(/Last day/) as HTMLInputElement

    // Past date is rejected
    fireEvent.change(firstDay, { target: { value: yesterday } })
    fireEvent.input(firstDay, { target: { value: yesterday } })
    expect(firstDay).toBeInvalid()

    // Valid future start date is accepted
    fireEvent.change(firstDay, { target: { value: start } })
    expect(firstDay).toHaveValue(start)
    expect(firstDay).toBeValid()

    // Same-day end date is invalid
    fireEvent.input(lastDay, { target: { value: start } })
    expect(lastDay).toBeInvalid()

    // Strictly later end date is accepted
    fireEvent.change(lastDay, { target: { value: end } })
    expect(lastDay).toHaveValue(end)
    expect(lastDay).toBeValid()

    // Moving start date on or after end date clears end date
    fireEvent.change(firstDay, { target: { value: laterStart } })
    expect(firstDay).toHaveValue(laterStart)
    expect(lastDay).toHaveValue('')
  })

  it('carries the destination country code and valid stay dates to hotel search, including on the last day', () => {
    const today = localToday()
    const start = addDays(today, 2)
    const end = addDays(today, 9)

    renderPlanner()

    const cityInput = screen.getByLabelText(/Where to/)
    fireEvent.focus(cityInput)
    fireEvent.change(cityInput, { target: { value: 'New York' } })
    fireEvent.click(screen.getByRole('button', { name: /New York/i }))
    fireEvent.change(screen.getByLabelText(/First day/), { target: { value: start } })
    fireEvent.change(screen.getByLabelText(/Last day/), { target: { value: end } })
    fireEvent.click(screen.getByRole('button', { name: 'Plan the days' }))

    const stayLink = screen.getByRole('link', { name: '+ Choose a stay' })
    const day1Params = new URLSearchParams(stayLink.getAttribute('href')!.split('?')[1])
    expect(day1Params.get('city')).toBe('New York')
    expect(day1Params.get('countryCode')).toBe('US')
    expect(day1Params.get('checkIn')).toBe(start)
    expect(day1Params.get('checkOut')).toBe(end)
    expect(day1Params.get('plan')).toBe('own')

    // On the last day, stay search still uses a valid multi-night range instead of checkIn === checkOut
    fireEvent.click(screen.getByRole('button', { name: /^Day 8,/ }))
    const lastDayStayLink = screen.getByRole('link', { name: '+ Choose a stay' })
    const lastDayParams = new URLSearchParams(lastDayStayLink.getAttribute('href')!.split('?')[1])
    expect(lastDayParams.get('checkIn')).toBe(start)
    expect(lastDayParams.get('checkOut')).toBe(end)
    expect(lastDayParams.get('countryCode')).toBe('US')
  })
})
