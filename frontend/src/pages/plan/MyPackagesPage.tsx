import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { listBookings, type Booking } from '../../api/bookings'
import { useAuth } from '../../auth/auth-context'
import { EmptyState, PageHeader } from '../../components'
import { useAsync } from '../../hooks/useAsync'
import { assetUrl } from '../../lib/assets'
import { formatDate } from '../bookings/booking-view'
import { daysOf } from './own-package'
import { PictureUpload } from '../admin/PictureUpload'
import { AddToCalendarButton } from '../home/AddToCalendarButton'
import { packageKey } from '../home/calendar-store'
import { destinationCode, destinationPhoto } from '../landing/landing-content'
import { PartStatusChip } from './PartStatusChip'
import { clearPlan } from './plan-store'
import {
  deletePackage,
  isLocked,
  listPackages,
  movePackage,
  partStatus,
  updateOwn,
  type PartStatus,
  type SavedPackage,
} from './saved-packages'

function byId(bookings: Booking[] | null | undefined): Map<number, Booking> {
  return new Map((bookings ?? []).map((booking) => [booking.id, booking]))
}

/** One line on where the payments of a package stand. */
function note(flight: PartStatus, stay: PartStatus): string {
  const parts = [flight, stay].filter((status) => status !== 'none')
  if (parts.length === 0) return 'Nothing is booked yet. Choose a flight or a stay to go on.'
  if (parts.every((status) => status === 'paid')) return 'Everything is paid.'
  if (parts.some((status) => status === 'pending')) return 'Something is waiting for payment. Open the package to pay or cancel it.'
  if (parts.some((status) => status === 'expired' || status === 'cancelled')) return 'A booking ended. Open the package to book it again.'
  return 'Not booked yet. Open the package to pay for it.'
}

/** The packages the traveller kept, with what has been paid and what is still waiting. */
export function MyPackagesPage() {
  const { user } = useAuth()
  const userId = user?.id ?? 0
  const [items, setItems] = useState<SavedPackage[]>(() => listPackages(userId))
  const { data } = useAsync(listBookings, [])
  const bookings = byId(data)
  // the package whose name is being changed, and what has been typed so far
  const [renaming, setRenaming] = useState<{ id: string; text: string } | null>(null)

  const move = (item: SavedPackage, by: -1 | 1) => setItems(movePackage(userId, item.id, by))
  const saveName = (event: FormEvent<HTMLFormElement>, item: SavedPackage) => {
    event.preventDefault()
    if (!renaming) return
    setItems(updateOwn(userId, item.id, { name: renaming.text.trim() || undefined }))
    setRenaming(null)
  }

  const remove = (item: SavedPackage) => {
    const locked = [item.bookings.flight, item.bookings.hotel].some(
      (id) => id !== undefined && isLocked(partStatus(bookings.get(id))),
    )
    if (locked) {
      window.alert('This package has a booking that is waiting for payment or paid. Cancel it first.')
      return
    }
    if (!window.confirm(`Delete ${item.own.name?.trim() || `the package to ${item.own.city}`}?`)) return
    deletePackage(userId, item.id)
    setItems(listPackages(userId))
  }

  return (
    <>
      <PageHeader title="My packages" subtitle="The packages you put together. Open one to change it or to see what is paid." />
      <p className="my-packages__new">
        <Link to="/plan" className="btn btn--primary" onClick={() => clearPlan()}>
          Make a new package
        </Link>
      </p>
      {items.length === 0 ? (
        <EmptyState
          title="No packages yet"
          description="Make your own package and press Save the package. It will wait here."
        />
      ) : (
        <ul className="my-packages">
          {items.map((item, index) => {
            const flight = partStatus(item.bookings.flight === undefined ? undefined : bookings.get(item.bookings.flight))
            const stay = partStatus(item.bookings.hotel === undefined ? undefined : bookings.get(item.bookings.hotel))
            const days = daysOf(item.own.startDate, item.own.endDate).length
            // a picture of the traveller's own, else the stay's, else the city's
            const photo =
              item.own.coverPhoto ??
              item.own.activities.find((activity) => activity.photos?.length)?.photos?.[0] ??
              item.plan.hotel?.hotel.mainPhotoUrl ??
              destinationPhoto(item.own.city)
            const name = item.own.name?.trim() || item.own.city
            return (
              <li key={item.id} className="my-package">
                {photo ? (
                  <img className="my-package__photo" src={assetUrl(photo)} alt="" />
                ) : (
                  <span className="my-package__photo my-package__photo--tile" aria-hidden="true">
                    {destinationCode(item.own.city)}
                  </span>
                )}
                <div className="my-package__body">
                  <div className="my-package__head">
                    {renaming?.id === item.id ? (
                      <form className="my-package__rename" onSubmit={(event) => saveName(event, item)}>
                        <input
                          className="input"
                          aria-label="Package name"
                          maxLength={60}
                          autoFocus
                          placeholder={item.own.city}
                          value={renaming.text}
                          onChange={(event) => setRenaming({ id: item.id, text: event.target.value })}
                          onKeyDown={(event) => {
                            if (event.key === 'Escape') setRenaming(null)
                          }}
                        />
                        <button type="submit" className="btn btn--primary btn--sm">
                          Save name
                        </button>
                        <button type="button" className="btn btn--secondary btn--sm" onClick={() => setRenaming(null)}>
                          Cancel
                        </button>
                      </form>
                    ) : (
                      <h2>{name}</h2>
                    )}
                    <span>
                      {formatDate(item.own.startDate)} – {formatDate(item.own.endDate)} · {days} days · {item.own.travelers} traveller
                      {item.own.travelers === 1 ? '' : 's'}
                    </span>
                  </div>
                  <div className="my-package__parts">
                    <span>
                      Flight {item.plan.flight ? <PartStatusChip status={flight} /> : <em>not chosen</em>}
                    </span>
                    <span>
                      Stay {item.plan.hotel ? <PartStatusChip status={stay} /> : <em>not chosen</em>}
                    </span>
                    <span>
                      {item.own.activities.length} thing{item.own.activities.length === 1 ? '' : 's'} to do
                    </span>
                  </div>
                  <p className="my-package__note">{note(item.plan.flight ? flight : 'none', item.plan.hotel ? stay : 'none')}</p>
                  <div className="summary-card__actions">
                    <Link to={`/my-packages/${item.id}`} className="btn btn--primary btn--sm">
                      Go to the package
                    </Link>
                    <button
                      type="button"
                      className="btn btn--secondary btn--sm"
                      onClick={() => setRenaming({ id: item.id, text: item.own.name ?? '' })}
                    >
                      Rename
                    </button>
                    <PictureUpload
                      scope="user"
                      label="Change photo"
                      onUploaded={(url) => setItems(updateOwn(userId, item.id, { coverPhoto: url }))}
                    />
                    {item.own.coverPhoto ? (
                      <button
                        type="button"
                        className="btn btn--secondary btn--sm"
                        onClick={() => setItems(updateOwn(userId, item.id, { coverPhoto: undefined }))}
                      >
                        Remove photo
                      </button>
                    ) : null}
                    <AddToCalendarButton calendarKey={packageKey(item.id)} />
                    <button type="button" className="btn btn--secondary btn--sm" onClick={() => remove(item)}>
                      Delete
                    </button>
                    <span className="booking-move my-package__move" role="group" aria-label={`Move ${name}`}>
                      <button type="button" aria-label="Move up" disabled={index === 0} onClick={() => move(item, -1)}>
                        ↑
                      </button>
                      <button
                        type="button"
                        aria-label="Move down"
                        disabled={index === items.length - 1}
                        onClick={() => move(item, 1)}
                      >
                        ↓
                      </button>
                    </span>
                  </div>
                </div>
              </li>
            )
          })}
        </ul>
      )}
    </>
  )
}
