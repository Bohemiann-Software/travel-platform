/**
 * Payment endpoints (WBS-7.2).
 */
import { api } from './client'
import type { PaymentStatus } from './types'

export interface PaymentStart {
  paymentId: number
  status: PaymentStatus
  /** The gateway's own page, where the traveller pays. */
  paymentPageUrl: string
}

export function startPayment(bookingId: number): Promise<PaymentStart> {
  return api.post<PaymentStart>(`/bookings/${bookingId}/payments`, undefined, { auth: true })
}

/** One checkout page for all of these bookings, for example a flight and a stay: the card is entered once. */
export function startPayments(bookingIds: number[]): Promise<PaymentStart> {
  if (bookingIds.length === 1) return startPayment(bookingIds[0])
  return api.post<PaymentStart>('/payments', { bookingIds }, { auth: true })
}
