import type { AdminBooking } from '../../api/admin'
import { PriceTag, StatusBadge, type TableColumn } from '../../components'

export const bookingColumns: TableColumn<AdminBooking>[] = [
  { key: 'ref', header: 'Reference', render: (b) => b.bookingNumber },
  { key: 'user', header: 'Email', render: (b) => b.userEmail ?? 'Deleted user' },
  { key: 'type', header: 'Type', render: (b) => b.itemType },
  {
    key: 'dates',
    header: 'Service dates',
    render: (b) => `${b.serviceStartDate} – ${b.serviceEndDate}`,
  },
  {
    key: 'amount',
    header: 'Total',
    render: (b) => <PriceTag amount={b.totalAmount} currency={b.currency} />,
  },
  {
    key: 'status',
    header: 'Status',
    render: (b) => <StatusBadge domain="booking" value={b.status} />,
  },
]
