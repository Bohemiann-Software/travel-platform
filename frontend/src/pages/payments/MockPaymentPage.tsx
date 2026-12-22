import { Link, useParams, useSearchParams } from 'react-router-dom'
import { listBookings } from '../../api/bookings'
import { getApiBaseUrl } from '../../api/client'
import { Button, Input, PriceTag } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { Receipt } from './Receipt'

/** Shown filled in and locked, so that nobody types a real card into a test page. */
const TEST_CARD = [
  { id: 'card-name', label: 'Name on card', value: 'Test Traveller', wide: true },
  { id: 'card-number', label: 'Card number', value: '5528 7900 0000 0008', wide: true },
  { id: 'card-expiry', label: 'Expiry', value: '12 / 30', wide: false },
  { id: 'card-cvc', label: 'CVC', value: '123', wide: false },
]

/**
 * Stands in for the gateway's payment page while the backend runs the mock gateway.
 * Like the real one, it returns the traveller with a form post to our callback. Only the
 * token is posted: the card fields have no name and are never sent.
 */
export function MockPaymentPage() {
  const { token } = useParams()
  const [params] = useSearchParams()
  const bookingNumber = params.get('bookingNumber')
  const { data: bookings } = useAsync(listBookings, [bookingNumber], {
    enabled: Boolean(bookingNumber),
  })
  // one checkout can cover a flight and a stay
  const numbers = bookingNumber?.split(',') ?? []
  const paidFor = bookings?.filter((item) => numbers.includes(item.bookingNumber)) ?? []
  const booking = paidFor[0]
  const total = paidFor.reduce((sum, item) => sum + Math.round(item.totalAmount * 100), 0) / 100
  const callback = `${getApiBaseUrl().replace(/\/$/, '')}/payments/iyzico/callback`

  return (
    <div className="receipt-page">
      <div className="receipt-page__head">
        <h1>Payment</h1>
      </div>
      <p>Test mode: no card is charged and no money is taken.</p>

      {paidFor.map((item) => (
        <Receipt key={item.id} booking={item} paid={false} />
      ))}

      <form method="post" action={callback}>
        <input type="hidden" name="token" value={token ?? ''} />
        <section className="payment-card" aria-labelledby="card-details">
          <h2 id="card-details">Card details</h2>
          <div className="payment-card__grid">
            {TEST_CARD.map((field) => (
              <div className={field.wide ? 'field payment-card__wide' : 'field'} key={field.id}>
                <label className="field__label" htmlFor={field.id}>
                  {field.label}
                </label>
                <Input id={field.id} value={field.value} readOnly />
              </div>
            ))}
          </div>
        </section>

        <div className="receipt-page__actions">
          <Button type="submit">
            {booking ? (
              <>
                Pay <PriceTag amount={total} currency={booking.currency} />
              </>
            ) : (
              'Pay'
            )}
          </Button>
          <Link
            className="btn btn--secondary"
            to={paidFor.length === 1 ? `/checkout/${booking.id}` : '/bookings'}
          >
            Cancel
          </Link>
        </div>
      </form>
    </div>
  )
}
