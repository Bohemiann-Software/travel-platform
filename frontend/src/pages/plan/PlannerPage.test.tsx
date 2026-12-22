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
})
