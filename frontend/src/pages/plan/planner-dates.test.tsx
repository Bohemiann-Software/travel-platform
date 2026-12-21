import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components'
import { PlannerPage } from './PlannerPage'

vi.mock('../../auth/auth-context', () => ({ useAuth: () => ({ isAuthenticated: true }) }))

describe('PlannerPage dates', () => {
  beforeEach(() => {
    window.localStorage.clear()
    window.sessionStorage.clear()
  })

  it.each(['First day', 'Last day'])('does not take a %s before today', async (label) => {
    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <ToastProvider>
          <PlannerPage />
        </ToastProvider>
      </MemoryRouter>,
    )
    const field = screen.getByLabelText<HTMLInputElement>(new RegExp(label))

    await user.type(field, '2000-01-01')
    await user.tab()

    // the picker either drops the date or marks the field wrong; it must not keep it as a good one
    await vi.waitFor(() => expect(field.value === '' || !field.validity.valid).toBe(true))
  })
})
