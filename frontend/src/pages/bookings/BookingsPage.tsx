import { useCallback, useState } from 'react'
import { Link } from 'react-router-dom'
import { listBookings, type Booking } from '../../api/bookings'
import {
  Button,
  EmptyState,
  ErrorMessage,
  PageHeader,
  PriceTag,
  SegmentedTabs,
  Skeleton,
  StatusBadge,
  Table,
  type TableColumn,
} from '../../components'
import { useAsync } from '../../hooks/useAsync'
import {
  bookingGroup,
  bookingSubtitle,
  bookingTitle,
  expiredReason,
  formatDate,
  isPayable,
  reviewPath,
} from './booking-view'
import { CancelBookingDialog } from './CancelBookingDialog'

const FILTERS = [
  { value: 'all', label: 'All' },
  { value: 'upcoming', label: 'Upcoming' },
  { value: 'past', label: 'Past' },
  { value: 'cancelled', label: 'Cancelled and expired' },
]

/** My bookings (design flow screen 15, FR-24, FR-25). */
export function BookingsPage() {
  const { data, error, reload } = useAsync(() => listBookings(), [])
  const [filter, setFilter] = useState('all')
  const [toCancel, setToCancel] = useState<Booking | null>(null)
  // read once, so that rendering stays pure; en-CA writes yyyy-mm-dd
  const [openedAt] = useState(() => new Date())
  const today = openedAt.toLocaleDateString('en-CA')

  const closeDialog = useCallback(() => setToCancel(null), [])
  const afterCancel = () => {
    setToCancel(null)
    reload()
  }

  const header = <PageHeader title="My bookings" />

  if (error) {
    return (
      <>
        {header}
        <ErrorMessage message={error} onRetry={reload} />
      </>
    )
  }

  // the old list stays on screen while it is read again
  if (!data) {
    return (
      <>
        {header}
        <Skeleton lines={6} height={18} />
      </>
    )
  }

  if (data.length === 0) {
    return (
      <>
        {header}
        <EmptyState
          title="No bookings yet"
          description="The stays you book appear here."
          action={<Link to="/hotels">Search stays</Link>}
        />
      </>
    )
  }

  const inGroup = (group: string) =>
    group === 'all' ? data : data.filter((booking) => bookingGroup(booking, today) === group)

  const columns: TableColumn<Booking>[] = [
    { key: 'date', header: 'Date', render: (booking) => formatDate(booking.serviceStartDate) },
    {
      key: 'booking',
      header: 'Booking',
      render: (booking) => (
        <>
          <b>{bookingTitle(booking)}</b>
          <span className="stay-row__per">{bookingSubtitle(booking)}</span>
        </>
      ),
    },
    { key: 'reference', header: 'Reference', render: (booking) => booking.bookingNumber },
    {
      key: 'status',
      header: 'Status',
      render: (booking) => (
        <>
          <StatusBadge domain="booking" value={booking.status} />
          {expiredReason(booking) ? <small className="booking-reason">{expiredReason(booking)}</small> : null}
        </>
      ),
    },
    {
      key: 'amount',
      header: 'Amount',
      render: (booking) => (
        <PriceTag
          amount={booking.totalAmount}
          currency={booking.currency}
          unit={booking.status === 'PENDING_PAYMENT' ? ' due' : undefined}
        />
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      render: (booking) =>
        isPayable(booking, openedAt) ? (
          <>
            <Link to={`/checkout/${booking.id}`}>Pay now</Link>{' '}
            <Button variant="secondary" size="sm" onClick={() => setToCancel(booking)}>
              Cancel
            </Button>
          </>
        ) : (
          <>
            <Link to={`/bookings/${booking.id}`}>Details</Link>
            {reviewPath(booking, today) ? (
              <>
                {' '}
                <Link to={reviewPath(booking, today) as string}>Write a review</Link>
              </>
            ) : null}
          </>
        ),
    },
  ]

  return (
    <div className="bookings-page">
      {header}
      <SegmentedTabs
        label="Filter bookings"
        options={FILTERS.map((option) => ({ ...option, count: inGroup(option.value).length }))}
        value={filter}
        onChange={setFilter}
      />
      <Table
        caption="My bookings"
        columns={columns}
        rows={inGroup(filter)}
        keyOf={(booking) => booking.id}
        emptyTitle="No bookings in this group"
      />
      <CancelBookingDialog booking={toCancel} onClose={closeDialog} onDone={afterCancel} />
    </div>
  )
}
