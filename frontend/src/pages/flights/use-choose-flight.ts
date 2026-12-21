import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '../../api/client'
import { createBooking } from '../../api/bookings'
import type { FlightOffer, PassengerCounts } from '../../api/flights'
import { useAuth } from '../../auth/auth-context'
import { useToast } from '../../components'
import { flightBooking } from '../plan/plan-store'

/**
 * "Choose this flight": a guest is sent to sign in and comes back to the same page; a signed-in traveller gets a
 * booking for the offer and goes straight to the payment page. The price on the booking is the one of the offer
 * that was on the screen.
 */
export function useChooseFlight(passengers: PassengerCounts) {
  const navigate = useNavigate()
  const location = useLocation()
  const { isAuthenticated } = useAuth()
  const { showToast } = useToast()
  const [choosing, setChoosing] = useState<string | null>(null)

  async function choose(offer: FlightOffer) {
    if (choosing) return
    if (!isAuthenticated) {
      navigate(`/login?next=${encodeURIComponent(`${location.pathname}${location.search}`)}`)
      return
    }
    setChoosing(offer.offerId)
    try {
      const travelers = passengers.adults + passengers.children + passengers.infants
      const booking = await createBooking(flightBooking({ offer, travelers }))
      navigate(`/checkout/${booking.id}`)
    } catch (cause) {
      showToast(cause instanceof ApiError ? cause.message : 'Could not start the booking. Please try again.', 'error')
      setChoosing(null)
    }
  }

  return { choose, choosing }
}
