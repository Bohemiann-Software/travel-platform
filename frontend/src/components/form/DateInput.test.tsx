import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it } from 'vitest'
import { DateInput } from './DateInput'

function DateForm() {
  const [value, setValue] = useState('2027-03-14')
  return (
    <form>
      <label htmlFor="date">Date</label>
      <DateInput id="date" value={value} onChange={setValue} min="2027-03-10" max="2027-03-20" required />
    </form>
  )
}

describe('DateInput', () => {
  it('shows an English calendar and selects an ISO date', async () => {
    const user = userEvent.setup()
    render(<DateForm />)

    await user.click(screen.getByLabelText('Date'))
    expect(screen.getByText('March 2027')).toBeInTheDocument()
    await user.click(screen.getByRole('gridcell', { name: /15 March 2027/ }))
    expect(screen.getByLabelText('Date')).toHaveValue('2027-03-15')
  })

  it('rejects invalid and out-of-range typed dates', () => {
    render(<DateForm />)
    const input = screen.getByLabelText('Date')
    fireEvent.input(input, { target: { value: '2027-02-31' } })
    expect(input).toBeInvalid()
    fireEvent.input(input, { target: { value: '2027-03-21' } })
    expect(input).toBeInvalid()
    fireEvent.input(input, { target: { value: '2027-03-16' } })
    expect(input).toBeValid()
  })
})
