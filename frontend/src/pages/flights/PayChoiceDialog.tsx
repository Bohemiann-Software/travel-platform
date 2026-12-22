import { useNavigate } from 'react-router-dom'
import type { Booking } from '../../api/bookings'
import { ConfirmDialog } from '../../components'

/**
 * After a flight was chosen: the booking exists and its price is held, so the traveller can pay now or come back
 * later from My bookings (closing the window also means "later").
 */
export function PayChoiceDialog({ booking }: { booking: Booking | null }) {
  const navigate = useNavigate()
  return (
    <ConfirmDialog
      open={booking !== null}
      tone="primary"
      title="Your flight is booked for 24 hours"
      message="The price is held for you. Pay now to confirm it, or pay later from My bookings before the hold runs out."
      confirmLabel="Pay now"
      cancelLabel="Pay later"
      onConfirm={() => booking && navigate(`/checkout/${booking.id}`)}
      onClose={() => booking && navigate(`/bookings/${booking.id}`)}
    />
  )
}
