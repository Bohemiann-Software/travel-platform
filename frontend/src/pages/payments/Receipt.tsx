import type { Booking } from '../../api/bookings'
import { PriceTag } from '../../components'
import { formatDate } from '../bookings/booking-view'

const plural = (count: number, word: string) => `${count} ${word}${count === 1 ? '' : 's'}`

/** What was booked and what it costs, laid out as a receipt (design flow screen 13). */
export function Receipt({ booking, paid }: { booking: Booking; paid: boolean }) {
  const { hotelName, city, roomName, nights, nightlyAmount, rooms = 1 } =
    booking.snapshotDetails ?? {}
  const stay = [hotelName, city].filter(Boolean).join(', ') || 'Your booking'
  const who = [roomName, plural(booking.travelerCount, 'traveller')].filter(Boolean).join(' · ')
  // shown only when the parts add up to what is actually charged
  const addsUp =
    nights !== undefined &&
    nightlyAmount !== undefined &&
    Math.abs(nights * nightlyAmount * rooms - booking.totalAmount) < 0.005 * nights * rooms + 0.005

  return (
    <div className="receipt">
      <div className="receipt__row">
        <div>
          <small>{paid ? 'Receipt' : 'Booking'}</small>
          <strong>{booking.bookingNumber}</strong>
        </div>
      </div>

      <div className="receipt__row">
        <div>
          <strong>{stay}</strong>
          <small>{who}</small>
        </div>
        <div className="receipt__end">
          {formatDate(booking.serviceStartDate)} – {formatDate(booking.serviceEndDate)}
          {nights ? <small>{plural(nights, 'night')}</small> : null}
        </div>
      </div>

      {addsUp ? (
        <div className="receipt__row">
          <span>
            {plural(nights, 'night')} × <PriceTag amount={nightlyAmount} currency={booking.currency} />
            {rooms > 1 ? ` × ${plural(rooms, 'room')}` : ''}
          </span>
          <span className="receipt__end">
            <PriceTag amount={booking.totalAmount} currency={booking.currency} />
          </span>
        </div>
      ) : null}

      <div className="receipt__row">
        <strong>{paid ? 'Total paid' : 'To pay'}</strong>
        <strong className="receipt__end">
          <PriceTag amount={booking.totalAmount} currency={booking.currency} />
        </strong>
      </div>
    </div>
  )
}
