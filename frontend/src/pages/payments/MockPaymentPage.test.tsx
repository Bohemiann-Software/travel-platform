import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Booking } from '../../api/bookings'
import { setToken } from '../../api/client'
import { MockPaymentPage } from './MockPaymentPage'

const BOOKING: Booking = {
  id: 7,
  bookingNumber: 'PRN-2HT6',
  itemType: 'HOTEL',
  hotelId: null,
  packageId: null,
  externalOfferId: 'offer-1',
  status: 'PENDING_PAYMENT',
  travelerCount: 2,
  serviceStartDate: '2099-03-16',
  serviceEndDate: '2099-03-19',
  totalAmount: 300,
  currency: 'EUR',
  snapshotDetails: { hotelName: 'Casa do Mercado' },
  expiresAt: '2099-01-01T00:00:00Z',
  cancelledAt: null,
  createdAt: '2026-12-10T12:00:00',
}

function renderPage(query = '') {
  return render(
    <MemoryRouter initialEntries={[`/mock-payment/mock-abc${query}`]}>
      <Routes>
        <Route path="/mock-payment/:token" element={<MockPaymentPage />} />
      </Routes>
    </MemoryRouter>,
  )
}

const payButton = () => screen.getByRole('button', { name: /^Pay/ })

describe('MockPaymentPage', () => {
  beforeEach(() => {
    window.localStorage.clear()
    setToken('traveller-token')
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          new Response(JSON.stringify({ success: true, message: 'Success', data: [BOOKING] }), {
            headers: { 'Content-Type': 'application/json' },
          }),
        ),
      ),
    )
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('is a payment page that still says no money is taken', () => {
    renderPage()

    expect(screen.getByRole('heading', { level: 1, name: 'Payment' })).toBeInTheDocument()
    expect(screen.getByText(/test mode/i)).toHaveTextContent(/no money is taken/i)
  })

  it('shows what is being paid and the amount on the button', async () => {
    renderPage('?bookingNumber=PRN-2HT6')

    expect(await screen.findByText('Casa do Mercado')).toBeInTheDocument()
    expect(screen.getByText('To pay')).toBeInTheDocument()
    expect(payButton()).toHaveTextContent(/Pay EUR\s*300\.00/)
  })

  it('charges both parts of one checkout together', async () => {
    const stay = { ...BOOKING, id: 8, bookingNumber: 'PRN-BED2', totalAmount: 147.48 }
    vi.stubGlobal(
      'fetch',
      vi.fn(() =>
        Promise.resolve(
          new Response(JSON.stringify({ success: true, message: 'Success', data: [BOOKING, stay] }), {
            headers: { 'Content-Type': 'application/json' },
          }),
        ),
      ),
    )
    renderPage('?bookingNumber=PRN-2HT6,PRN-BED2')

    expect(await screen.findAllByText('To pay')).toHaveLength(2)
    expect(payButton()).toHaveTextContent(/Pay EUR\s*447\.48/)
  })

  it('shows a filled-in test card that cannot be changed and is never sent', () => {
    renderPage()

    for (const label of ['Name on card', 'Card number', 'Expiry', 'CVC']) {
      const field = screen.getByLabelText(label)
      expect(field).toHaveAttribute('readonly')
      expect(field).not.toHaveAttribute('name')
    }
  })

  it('pays by posting the token to the backend callback, as the real gateway does', () => {
    renderPage()

    const form = payButton().closest('form')!
    expect(form).toHaveAttribute('method', 'post')
    expect(form).toHaveAttribute('action', 'http://localhost:8080/api/v1/payments/iyzico/callback')
    expect(form.querySelector('input[name="token"]')).toHaveValue('mock-abc')
    expect(form.querySelectorAll('input[name]')).toHaveLength(1)
  })

  it('goes back to checkout when cancelled', async () => {
    renderPage('?bookingNumber=PRN-2HT6')
    await screen.findByText('Casa do Mercado')

    expect(screen.getByRole('link', { name: 'Cancel' })).toHaveAttribute('href', '/checkout/7')
  })

  it('still pays and can be left when the booking is not known', () => {
    renderPage()

    expect(payButton()).toHaveTextContent(/^Pay$/)
    expect(screen.getByRole('link', { name: 'Cancel' })).toHaveAttribute('href', '/bookings')
  })
})
