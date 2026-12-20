import { useCallback, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  Button,
  ConfirmDialog,
  EmptyState,
  ErrorMessage,
  FormField,
  Input,
  Modal,
  PageHeader,
  Skeleton,
  Textarea,
  useToast,
} from '../../components'
import type {
  ItineraryItemRequest,
  ItineraryItemResponse,
  ItineraryItemType,
  TripDayResponse,
  TripResponse,
} from '../../api/trips'
import {
  addItineraryItem,
  getTrip,
  removeItineraryItem,
  reorderItineraryItems,
  updateItineraryItem,
} from '../../api/trips'
import { useAsync } from '../../hooks/useAsync'
import { TripSummary } from './TripSummary'

interface ItineraryItemDraft {
  itemType: ItineraryItemType
  bookingId: string
  hotelId: string
  activityId: string
  title: string
  startTime: string
  notes: string
}

function emptyItemDraft(itemType: ItineraryItemType): ItineraryItemDraft {
  return {
    itemType,
    bookingId: '',
    hotelId: '',
    activityId: '',
    title: '',
    startTime: '',
    notes: '',
  }
}

function toUtcDate(value: string): Date {
  return new Date(`${value}T00:00:00Z`)
}

function formatDayDate(value: string, options: Intl.DateTimeFormatOptions): string {
  return new Intl.DateTimeFormat('en-GB', { ...options, timeZone: 'UTC' }).format(toUtcDate(value))
}

function itemTitle(item: ItineraryItemResponse): string {
  if (item.title?.trim()) return item.title
  if (item.bookingId !== null) return `${item.itemType} booking #${item.bookingId}`
  if (item.hotelId !== null) return `Hotel reference #${item.hotelId}`
  if (item.activityId !== null) return `Activity reference #${item.activityId}`
  return item.itemType
}

function countItems(trip: TripResponse): number {
  return trip.days.reduce((total, day) => total + day.items.length, 0)
}

function formatTimeForInput(value: string | null): string {
  return value ? value.slice(0, 5) : ''
}

function formatTimeForRequest(value: string): string | undefined {
  if (!value) return undefined
  return value.length === 5 ? `${value}:00` : value
}

function parseOptionalId(value: string, label: string): number | undefined {
  if (!value.trim()) return undefined
  const parsed = Number(value)
  if (!Number.isSafeInteger(parsed) || parsed < 1) {
    throw new Error(`${label} must be a positive whole number.`)
  }
  return parsed
}

function DayStrip({
  days,
  activeDayNumber,
  onSelect,
}: {
  days: TripDayResponse[]
  activeDayNumber: number
  onSelect: (dayNumber: number) => void
}) {
  return (
    <nav className="trip-day-strip" aria-label="Trip days">
      {days.map((day) => (
        <button
          className={[
            'trip-day-strip__day',
            day.dayNumber === activeDayNumber ? 'trip-day-strip__day--active' : '',
          ]
            .filter(Boolean)
            .join(' ')}
          type="button"
          key={day.id}
          aria-pressed={day.dayNumber === activeDayNumber}
          aria-label={`Day ${day.dayNumber}, ${formatDayDate(day.dayDate, {
            weekday: 'short',
            day: 'numeric',
            month: 'short',
          })}`}
          onClick={() => onSelect(day.dayNumber)}
        >
          <span className="trip-day-strip__date">
            {formatDayDate(day.dayDate, { weekday: 'short', day: 'numeric' }).toUpperCase()}
          </span>
          <span className="trip-day-strip__destination">{day.items.length} items</span>
        </button>
      ))}
    </nav>
  )
}

function DayTimeline({
  day,
  onEdit,
  onRemove,
  onMove,
}: {
  day: TripDayResponse
  onEdit: (item: ItineraryItemResponse) => void
  onRemove: (item: ItineraryItemResponse) => void
  onMove: (item: ItineraryItemResponse, offset: -1 | 1) => void
}) {
  const items = [...day.items].sort(
    (first, second) => first.position - second.position || first.id - second.id,
  )

  if (items.length === 0) {
    return (
      <EmptyState
        title="No items planned for this day"
        description="Add an activity or note when you are ready."
      />
    )
  }

  return (
    <ol className="itinerary-timeline">
      {items.map((item, index) => (
        <li className="itinerary-timeline__item" key={item.id}>
          <time className="itinerary-timeline__time">
            {item.startTime ? item.startTime.slice(0, 5) : '—'}
          </time>
          <div className="itinerary-timeline__content">
            <p className="itinerary-timeline__type">{item.itemType}</p>
            <h3>{itemTitle(item)}</h3>
            {item.notes ? <p>{item.notes}</p> : null}
            <div className="itinerary-item__actions">
              <Button
                variant="ghost"
                size="sm"
                aria-label={`Move ${itemTitle(item)} up`}
                disabled={index === 0}
                onClick={() => onMove(item, -1)}
              >
                Move up
              </Button>
              <Button
                variant="ghost"
                size="sm"
                aria-label={`Move ${itemTitle(item)} down`}
                disabled={index === items.length - 1}
                onClick={() => onMove(item, 1)}
              >
                Move down
              </Button>
              <Button
                variant="secondary"
                size="sm"
                aria-label={`Edit ${itemTitle(item)}`}
                onClick={() => onEdit(item)}
              >
                Edit
              </Button>
              <Button
                variant="ghost"
                size="sm"
                aria-label={`Remove ${itemTitle(item)}`}
                onClick={() => onRemove(item)}
              >
                Remove
              </Button>
            </div>
          </div>
        </li>
      ))}
    </ol>
  )
}

export function TripPlannerPage() {
  const { tripId = '' } = useParams()
  const id = Number(tripId)
  const validId = Number.isSafeInteger(id) && id > 0
  const detail = useAsync(() => getTrip(id), [id], { enabled: validId })
  const [daySelection, setDaySelection] = useState<{
    tripId: string
    dayNumber: number | null
  }>({ tripId, dayNumber: null })
  const selectedDayNumber = daySelection.tripId === tripId ? daySelection.dayNumber : null
  const { showToast } = useToast()
  const [creatingItemType, setCreatingItemType] = useState<ItineraryItemType | null>(null)
  const [creatingNote, setCreatingNote] = useState(false)
  const [editingItem, setEditingItem] = useState<ItineraryItemResponse | null>(null)
  const [itemDraft, setItemDraft] = useState<ItineraryItemDraft | null>(null)
  const [itemFormError, setItemFormError] = useState<string | null>(null)
  const [savingItem, setSavingItem] = useState(false)
  const [itemToRemove, setItemToRemove] = useState<ItineraryItemResponse | null>(null)
  const [removingItem, setRemovingItem] = useState(false)
  const [reordering, setReordering] = useState(false)

  const closeItemEditor = useCallback(() => {
    if (savingItem) return
    setCreatingItemType(null)
    setCreatingNote(false)
    setEditingItem(null)
    setItemDraft(null)
    setItemFormError(null)
  }, [savingItem])

  const openNewItemEditor = (itemType: ItineraryItemType, isNote = false) => {
    setCreatingItemType(itemType)
    setCreatingNote(isNote)
    setEditingItem(null)
    setItemDraft(emptyItemDraft(itemType))
    setItemFormError(null)
  }

  const openExistingItemEditor = (item: ItineraryItemResponse) => {
    setCreatingItemType(null)
    setCreatingNote(false)
    setEditingItem(item)
    setItemDraft({
      itemType: item.itemType,
      bookingId: item.bookingId?.toString() ?? '',
      hotelId: item.hotelId?.toString() ?? '',
      activityId: item.activityId?.toString() ?? '',
      title: item.title ?? '',
      startTime: formatTimeForInput(item.startTime),
      notes: item.notes ?? '',
    })
    setItemFormError(null)
  }

  const submitItem = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!trip || !activeDay || !itemDraft) return

    setItemFormError(null)
    let request: ItineraryItemRequest
    try {
      request = {
        itemType: itemDraft.itemType,
        bookingId: parseOptionalId(itemDraft.bookingId, 'Booking ID'),
        hotelId: parseOptionalId(itemDraft.hotelId, 'Hotel ID'),
        activityId: parseOptionalId(itemDraft.activityId, 'Activity ID'),
        title: itemDraft.title.trim() || undefined,
        startTime: formatTimeForRequest(itemDraft.startTime),
        notes: itemDraft.notes.trim() || undefined,
      }
    } catch (error) {
      setItemFormError(error instanceof Error ? error.message : 'Check the item references.')
      return
    }

    setSavingItem(true)
    try {
      if (editingItem) {
        await updateItineraryItem(trip.id, activeDay.dayNumber, editingItem.id, request)
      } else {
        await addItineraryItem(trip.id, activeDay.dayNumber, request)
      }
      showToast(editingItem ? 'Itinerary item updated.' : 'Itinerary item added.', 'success')
      setCreatingItemType(null)
      setCreatingNote(false)
      setEditingItem(null)
      setItemDraft(null)
      detail.reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'Could not save this itinerary item.', 'error')
    } finally {
      setSavingItem(false)
    }
  }

  const confirmRemoveItem = async () => {
    if (!trip || !activeDay || !itemToRemove) return

    setRemovingItem(true)
    try {
      await removeItineraryItem(trip.id, activeDay.dayNumber, itemToRemove.id)
      showToast('Itinerary item removed.', 'success')
      setItemToRemove(null)
      detail.reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'Could not remove this itinerary item.', 'error')
    } finally {
      setRemovingItem(false)
    }
  }

  const moveItem = async (item: ItineraryItemResponse, offset: -1 | 1) => {
    if (!trip || !activeDay || reordering) return
    const orderedItems = [...activeDay.items].sort(
      (first, second) => first.position - second.position || first.id - second.id,
    )
    const itemIndex = orderedItems.findIndex((candidate) => candidate.id === item.id)
    const targetIndex = itemIndex + offset
    if (itemIndex < 0 || targetIndex < 0 || targetIndex >= orderedItems.length) return

    const nextItems = [...orderedItems]
    ;[nextItems[itemIndex], nextItems[targetIndex]] = [nextItems[targetIndex], nextItems[itemIndex]]
    setReordering(true)
    try {
      await reorderItineraryItems(
        trip.id,
        activeDay.dayNumber,
        nextItems.map((candidate) => candidate.id),
      )
      detail.reload()
    } catch (error) {
      showToast(error instanceof Error ? error.message : 'Could not reorder these items.', 'error')
    } finally {
      setReordering(false)
    }
  }

  if (!validId) {
    return (
      <>
        <PageHeader title="Trip planner" />
        <EmptyState title="Invalid trip id" action={<Link to="/trips">All trips</Link>} />
      </>
    )
  }

  if (detail.loading) {
    return (
      <>
        <PageHeader title="Trip planner" subtitle="Loading your itinerary…" />
        <Skeleton lines={7} height={18} />
      </>
    )
  }

  if (detail.error) {
    return (
      <>
        <PageHeader title="Trip planner" />
        <ErrorMessage message={detail.error} onRetry={detail.reload} />
        <p className="trip-planner__back">
          <Link to="/trips">All trips</Link>
        </p>
      </>
    )
  }

  const trip = detail.data
  if (!trip) {
    return (
      <>
        <PageHeader title="Trip planner" />
        <EmptyState
          title="This trip could not be found"
          description="It may have been deleted or is no longer available."
          action={<Link to="/trips">All trips</Link>}
        />
      </>
    )
  }

  const activeDay =
    trip.days.find((day) => day.dayNumber === selectedDayNumber) ?? trip.days[0] ?? null
  const totalItems = countItems(trip)

  return (
    <>
      <p className="breadcrumb">
        <Link to="/trips">All trips</Link>
      </p>
      <PageHeader
        title={trip.title}
        subtitle={`${trip.destination} · ${formatDayDate(trip.startDate, {
          day: 'numeric',
          month: 'short',
          year: 'numeric',
        })} - ${formatDayDate(trip.endDate, { day: 'numeric', month: 'short', year: 'numeric' })}`}
      />

      <TripSummary trip={trip} onChanged={detail.reload} />

      <div className="trip-planner">
        <div className="trip-planner__main">
          {trip.days.length > 0 ? (
            <>
              <DayStrip
                days={trip.days}
                activeDayNumber={activeDay?.dayNumber ?? 0}
                onSelect={(dayNumber) => setDaySelection({ tripId, dayNumber })}
              />
              {activeDay ? (
                <section className="trip-planner__day" aria-labelledby="active-trip-day">
                  <div className="trip-planner__day-heading">
                    <h2 id="active-trip-day">
                      Day {activeDay.dayNumber} ·{' '}
                      {formatDayDate(activeDay.dayDate, {
                        weekday: 'long',
                        day: 'numeric',
                        month: 'long',
                      })}
                    </h2>
                    <span>{activeDay.items.length} items</span>
                  </div>
                  <DayTimeline
                    day={activeDay}
                    onEdit={openExistingItemEditor}
                    onRemove={setItemToRemove}
                    onMove={(item, offset) => void moveItem(item, offset)}
                  />
                  <div className="itinerary-add-actions" aria-label="Add itinerary items">
                    <Button variant="secondary" size="sm" onClick={() => openNewItemEditor('FLIGHT')}>
                      Add flight
                    </Button>
                    <Button variant="secondary" size="sm" onClick={() => openNewItemEditor('HOTEL')}>
                      Add hotel
                    </Button>
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => openNewItemEditor('ACTIVITY')}
                    >
                      Add activity
                    </Button>
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => openNewItemEditor('ACTIVITY', true)}
                    >
                      Add note
                    </Button>
                  </div>
                </section>
              ) : null}
            </>
          ) : (
            <EmptyState title="No days in this trip" />
          )}
        </div>

        <aside className="trip-planner__rail">
          <section className="trip-overview">
            <h2>Trip overview</h2>
            <dl>
              <div>
                <dt>Destination</dt>
                <dd>{trip.destination}</dd>
              </div>
              <div>
                <dt>Days</dt>
                <dd>{trip.days.length}</dd>
              </div>
              <div>
                <dt>Planned items</dt>
                <dd>{totalItems}</dd>
              </div>
            </dl>
          </section>
        </aside>
      </div>

      {itemDraft ? (
        <Modal
          open
          title={
            editingItem
              ? 'Edit itinerary item'
              : creatingNote
                ? 'Add a note'
                : `Add ${creatingItemType?.toLowerCase() ?? 'item'}`
          }
          onClose={closeItemEditor}
        >
          <form onSubmit={submitItem}>
            <div className="search-bar__fields">
              {creatingItemType === 'FLIGHT' || itemDraft.itemType === 'FLIGHT' ? (
                <FormField id="item-booking-id" label="Booking ID">
                  <Input
                    id="item-booking-id"
                    type="number"
                    min="1"
                    step="1"
                    value={itemDraft.bookingId}
                    onChange={(event) =>
                      setItemDraft((current) =>
                        current ? { ...current, bookingId: event.target.value } : current,
                      )
                    }
                  />
                </FormField>
              ) : null}
              {itemDraft.itemType === 'HOTEL' ? (
                <>
                  <FormField id="item-hotel-id" label="Hotel ID">
                    <Input
                      id="item-hotel-id"
                      type="number"
                      min="1"
                      step="1"
                      value={itemDraft.hotelId}
                      onChange={(event) =>
                        setItemDraft((current) =>
                          current ? { ...current, hotelId: event.target.value } : current,
                        )
                      }
                    />
                  </FormField>
                  {editingItem ? (
                    <FormField id="item-hotel-booking-id" label="Booking ID">
                      <Input
                        id="item-hotel-booking-id"
                        type="number"
                        min="1"
                        step="1"
                        value={itemDraft.bookingId}
                        onChange={(event) =>
                          setItemDraft((current) =>
                            current ? { ...current, bookingId: event.target.value } : current,
                          )
                        }
                      />
                    </FormField>
                  ) : null}
                </>
              ) : null}
              {itemDraft.itemType === 'ACTIVITY' ? (
                <FormField id="item-activity-id" label="Activity ID">
                  <Input
                    id="item-activity-id"
                    type="number"
                    min="1"
                    step="1"
                    value={itemDraft.activityId}
                    onChange={(event) =>
                      setItemDraft((current) =>
                        current ? { ...current, activityId: event.target.value } : current,
                      )
                    }
                  />
                </FormField>
              ) : null}
              <FormField id="item-title" label="Item title" required>
                <Input
                  id="item-title"
                  value={itemDraft.title}
                  onChange={(event) =>
                    setItemDraft((current) =>
                      current ? { ...current, title: event.target.value } : current,
                    )
                  }
                  maxLength={255}
                  required
                />
              </FormField>
              <FormField id="item-start-time" label="Start time">
                <Input
                  id="item-start-time"
                  type="time"
                  value={itemDraft.startTime}
                  onChange={(event) =>
                    setItemDraft((current) =>
                      current ? { ...current, startTime: event.target.value } : current,
                    )
                  }
                />
              </FormField>
              <FormField id="item-notes" label="Notes">
                <Textarea
                  id="item-notes"
                  value={itemDraft.notes}
                  onChange={(event) =>
                    setItemDraft((current) =>
                      current ? { ...current, notes: event.target.value } : current,
                    )
                  }
                  rows={3}
                />
              </FormField>
            </div>
            {itemFormError ? (
              <p className="field__error" role="alert">
                {itemFormError}
              </p>
            ) : null}
            <div className="modal__footer">
              <Button type="submit" variant="accent" loading={savingItem}>
                Save item
              </Button>
              <Button variant="secondary" onClick={closeItemEditor} disabled={savingItem}>
                Cancel
              </Button>
            </div>
          </form>
        </Modal>
      ) : null}

      <ConfirmDialog
        open={itemToRemove !== null}
        title="Remove itinerary item?"
        message={`Remove ${itemToRemove ? itemTitle(itemToRemove) : 'this item'} from this day?`}
        confirmLabel="Remove item"
        loading={removingItem}
        onConfirm={() => void confirmRemoveItem()}
        onClose={() => {
          if (!removingItem) setItemToRemove(null)
        }}
      />
    </>
  )
}
