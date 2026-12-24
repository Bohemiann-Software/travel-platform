import { assetUrl } from '../../lib/assets'
import { addDays, localToday } from '../../lib/dates'
import { PictureUpload } from '../admin/PictureUpload'
import { useMemo, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../../auth/auth-context'
import { Button, DateInput, FormField, Input, PageHeader, useToast } from '../../components'
import { RouteMap } from '../../components/map/RouteMap'
import { StopsMap, type Stop } from '../../components/map/StopsMap'
import { AirportInput } from '../flights/AirportInput'
import { airportOfCity, airportPlace, cityPlace, countryOfCity } from '../flights/airport-coordinates'
import { SliceLine } from '../flights/FlightRow'
import { money } from '../flights/flight-format'
import { formatDate } from '../bookings/booking-view'
import {
  blocksOn,
  checkOutOn,
  daysOf,
  flightSlicesOn,
  moveBlock,
  readOwnPackage,
  stayOn,
  writeOwnPackage,
  type OwnPackage,
} from './own-package'
import { suggestPlaces, type PlaceSuggestion } from './place-suggest'
import { clearPlan, readPlan, removeFromPlan, writePlan, type Plan } from './plan-store'
import { getPackage, newPackageId, savePackage } from './saved-packages'

function dayLabel(day: string): { weekday: string; date: string } {
  const date = new Date(`${day}T12:00:00Z`)
  return {
    weekday: new Intl.DateTimeFormat('en-GB', { weekday: 'short', timeZone: 'UTC' }).format(date),
    date: new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', timeZone: 'UTC' }).format(date),
  }
}

function plain(text: string): string {
  return text.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim()
}

/** The city box: what is typed finds cities and countries below it ("t" gives Turkey and Trabzon, "i" Iceland and India). */
function PlaceBox({
  value,
  onChange,
}: {
  value: string
  onChange: (city: string, countryCode?: string) => void
}) {
  const [open, setOpen] = useState(false)
  const found = open ? suggestPlaces(value) : []
  const pick = (place: PlaceSuggestion) => {
    onChange(place.city, place.countryCode)
    setOpen(false)
  }
  return (
    <div className="place-box">
      <Input
        id="own-city"
        value={value}
        autoComplete="off"
        role="combobox"
        aria-expanded={found.length > 0}
        aria-controls="own-city-list"
        placeholder="City or country"
        onChange={(event) => {
          const next = event.target.value
          onChange(next, countryOfCity(next) ?? undefined)
          setOpen(true)
        }}
        onFocus={() => setOpen(true)}
        onBlur={() => window.setTimeout(() => setOpen(false), 120)}
      />
      {found.length > 0 ? (
        <ul className="place-box__list" id="own-city-list" role="listbox">
          {found.map((place) => (
            <li key={place.city} role="option" aria-selected="false">
              <button type="button" onMouseDown={(event) => event.preventDefault()} onClick={() => pick(place)}>
                <strong>{place.city}</strong>
                <span>
                  {place.country} · {place.countryCode}
                </span>
              </button>
            </li>
          ))}
        </ul>
      ) : null}
    </div>
  )
}

function SetupForm({ onDone }: { onDone: (value: OwnPackage) => void }) {
  const [city, setCity] = useState('')
  const [countryCode, setCountryCode] = useState<string | undefined>(undefined)
  const [origin, setOrigin] = useState('')
  const [startDate, setStartDate] = useState('')
  const [endDate, setEndDate] = useState('')
  const [travelers, setTravelers] = useState(1)
  const [error, setError] = useState<string | null>(null)

  const today = localToday()
  const endMin = startDate ? addDays(startDate, 1) : today

  const changeStartDate = (value: string) => {
    if (value && value < today) return
    setStartDate(value)
    if (value && endDate && endDate <= value) setEndDate('')
  }

  const changeEndDate = (value: string) => {
    if (value && value < endMin) return
    setEndDate(value)
  }

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!city.trim() || !startDate || !endDate) return setError('Fill in the city and both dates.')
    if (startDate < today) return setError('The first day cannot be before today.')
    if (endDate <= startDate) return setError('The last day must be after the first day.')
    if (daysOf(startDate, endDate).length > 30) return setError('A package can be 30 days long at most.')
    const trimmedCity = city.trim()
    const resolvedCountry = countryCode || countryOfCity(trimmedCity) || undefined
    onDone({
      city: trimmedCity,
      ...(resolvedCountry ? { countryCode: resolvedCountry } : {}),
      origin: origin.trim(),
      startDate,
      endDate,
      travelers,
      activities: [],
    })
  }

  return (
    <form className="search-bar planner-setup search-bar--centred-submit" onSubmit={submit}>
      <div className="search-bar__fields">
        <FormField id="own-city" label="Where to" required>
          <PlaceBox
            value={city}
            onChange={(nextCity, nextCountry) => {
              setCity(nextCity)
              setCountryCode(nextCountry)
            }}
          />
        </FormField>
        <FormField id="own-origin" label="Flying from">
          <AirportInput id="own-origin" value={origin} placeholder="IST" onChange={setOrigin} required={false} />
        </FormField>
        <FormField id="own-start" label="First day" required>
          <DateInput id="own-start" min={today} value={startDate} onChange={changeStartDate} />
        </FormField>
        <FormField id="own-end" label="Last day" required>
          <DateInput id="own-end" min={endMin} value={endDate} onChange={changeEndDate} />
        </FormField>
        <FormField id="own-travelers" label="Travellers">
          <Input
            id="own-travelers"
            type="number"
            min={1}
            max={9}
            value={travelers}
            onChange={(event) => setTravelers(Math.min(9, Math.max(1, Number(event.target.value) || 1)))}
          />
        </FormField>
        <Button type="submit">Plan the days</Button>
      </div>
      {error ? (
        <p role="alert" className="field__error">
          {error}
        </p>
      ) : null}
    </form>
  )
}

const KIND_LABEL = { flight: 'Flight', stay: 'Stay', checkout: 'Check-out', activity: 'Thing to do' } as const

/**
 * Make your own package: the days on top, the plan of the chosen day on the left and its map on the right.
 * A flight or a stay is chosen on the search pages, which come back here; a two-way flight shows on both of its
 * dates and a stay on every one of its nights. The blocks of a day can be dragged into the order of the day, and
 * the map follows it: the stay in yellow, the airport in red, the things to do numbered in that order.
 */
export function PlannerPage({ locked = {} }: { locked?: { flight?: boolean; hotel?: boolean } }) {
  const navigate = useNavigate()
  const { user } = useAuth()
  const { showToast } = useToast()
  const userId = user?.id ?? 0
  const [own, setOwn] = useState<OwnPackage | null>(() => readOwnPackage())
  const [plan, setPlan] = useState<Plan>(() => readPlan())
  const [active, setActive] = useState(0)
  const [title, setTitle] = useState('')
  const [time, setTime] = useState('')
  const [lat, setLat] = useState('')
  const [lon, setLon] = useState('')
  const [picking, setPicking] = useState(false)
  const [photos, setPhotos] = useState<string[]>([])
  const [dragged, setDragged] = useState<string | null>(null)
  const [over, setOver] = useState<string | null>(null)

  const days = useMemo(() => (own ? daysOf(own.startDate, own.endDate) : []), [own])

  if (!own) {
    return (
      <>
        <PageHeader title="Make your own package" subtitle="Say where and when, then fill each day your way." />
        <SetupForm
          onDone={(value) => {
            writeOwnPackage(value)
            setOwn(value)
          }}
        />
      </>
    )
  }

  /** A kept package is kept again at every change, so what was moved after paying stays moved. */
  const persist = (nextOwn: OwnPackage, nextPlan: Plan) => {
    if (!nextOwn.savedId) return
    const kept = getPackage(userId, nextOwn.savedId)
    savePackage(userId, {
      id: nextOwn.savedId,
      savedAt: '',
      own: nextOwn,
      plan: nextPlan,
      bookings: kept?.bookings ?? {},
    })
  }
  const update = (next: OwnPackage) => {
    writeOwnPackage(next)
    setOwn(next)
    persist(next, plan)
  }
  const dropPart = (part: 'flight' | 'hotel') => {
    const next = removeFromPlan(part)
    setPlan(next)
    persist(own, next)
  }
  const keep = () => {
    const id = own.savedId ?? newPackageId()
    const kept = getPackage(userId, id)
    const next = { ...own, savedId: id }
    savePackage(userId, { id, savedAt: '', own: next, plan, bookings: kept?.bookings ?? {} })
    writeOwnPackage(next)
    writePlan(plan)
    setOwn(next)
    showToast('Saved in My packages.', 'success')
  }

  const day = days[Math.min(active, days.length - 1)]
  // a flight on a day that is not in the package would be chosen and then not be seen anywhere
  const flightDates = (plan.flight?.offer.slices ?? []).map((slice) => slice.departingAtLocal.slice(0, 10))
  const outside = flightDates.length > 0 && flightDates.some((date) => !days.includes(date)) ? flightDates.filter((date) => !days.includes(date)) : null
  const blocks = blocksOn(own, plan, day)
  const slices = flightSlicesOn(plan, day)
  const stay = stayOn(plan, day)
  const leaving = checkOutOn(plan, day)
  const code = airportOfCity(own.city)?.code ?? ''
  const cityFold = plain(own.city)
  const homeAirports = (flightCodes: string[]) =>
    flightCodes.filter((flightCode) => plain(airportPlace(flightCode)?.city ?? '') === cityFold)

  const flightHref = () => {
    const params = new URLSearchParams({
      destination: code,
      departureDate: day,
      adults: String(own.travelers),
      plan: 'own',
    })
    if (own.origin) params.set('origin', own.origin)
    if (day === own.startDate && own.endDate > own.startDate) params.set('returnDate', own.endDate)
    return `/flights?${params.toString()}`
  }
  const stayHref = () => {
    const checkIn = day < own.endDate ? day : own.startDate
    const params = new URLSearchParams({
      city: own.city,
      checkIn,
      checkOut: own.endDate,
      adults: String(own.travelers),
      rooms: '1',
      plan: 'own',
    })
    const countryCode = own.countryCode || countryOfCity(own.city)
    if (countryCode) params.set('countryCode', countryCode)
    // a flight that lands in the city on this day: the stays are shown with its airport on the map
    const arriving = slices.flatMap((slice) => homeAirports([slice.destinationCode]))
    if (arriving[0]) params.set('airport', arriving[0])
    return `/hotels?${params.toString()}`
  }

  const place = lat.trim() !== '' && lon.trim() !== '' && !Number.isNaN(Number(lat)) && !Number.isNaN(Number(lon))
    ? { lat: Number(lat), lon: Number(lon) }
    : null

  const addActivity = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!title.trim()) return
    update({
      ...own,
      activities: [
        ...own.activities,
        { id: `${Date.now()}-${own.activities.length}`, day, title: title.trim(), time, ...(place ?? {}), ...(photos.length > 0 ? { photos } : {}) },
      ],
    })
    setTitle('')
    setTime('')
    setLat('')
    setLon('')
    setPhotos([])
    setPicking(false)
  }

  const drop = (before: string | null) => {
    if (dragged && dragged !== before) update(moveBlock(own, plan, day, dragged, before))
    setDragged(null)
    setOver(null)
  }
  const shift = (id: string, by: -1 | 1) => {
    const ids = blocks.map((block) => block.id)
    const at = ids.indexOf(id)
    if (by === -1 && at > 0) update(moveBlock(own, plan, day, id, ids[at - 1]))
    if (by === 1 && at < ids.length - 1) update(moveBlock(own, plan, day, id, ids[at + 2] ?? null))
  }

  // the map, in the order of the day
  const stops: Stop[] = []
  let number = 0
  for (const block of blocks) {
    if (block.kind === 'flight') {
      for (const slice of slices) {
        const arriving = homeAirports([slice.destinationCode])[0]
        const leaving = homeAirports([slice.originCode])[0]
        const airportCode = arriving ?? leaving
        const spot = airportCode ? airportPlace(airportCode) : null
        if (airportCode && spot) {
          stops.push({ id: `air-${stops.length}`, name: `${airportCode} airport`, lat: spot.lat, lon: spot.lon, tone: 'airport' })
        }
      }
    } else if (block.kind === 'stay' || block.kind === 'checkout') {
      const choice = block.kind === 'stay' ? stay : leaving
      if (choice && typeof choice.hotel.latitude === 'number' && typeof choice.hotel.longitude === 'number') {
        stops.push({ id: 'hotel', name: choice.hotel.name, lat: choice.hotel.latitude, lon: choice.hotel.longitude, tone: 'hotel' })
      }
    } else if (block.activity) {
      number += 1 // an activity without a place still has its number: the next one keeps its own
      const { lat: aLat, lon: aLon } = block.activity
      if (typeof aLat === 'number' && typeof aLon === 'number') {
        stops.push({ id: block.id, name: block.activity.title, lat: aLat, lon: aLon, tone: 'stop', number })
      }
    }
  }

  // the evening ends where the night is spent: back to the hotel after the last thing of the day
  if (stay && typeof stay.hotel.latitude === 'number' && typeof stay.hotel.longitude === 'number') {
    const last = stops[stops.length - 1]
    if (last && last.id !== 'hotel' && last.tone === 'stop') {
      stops.push({ id: 'hotel-back', name: `${stay.hotel.name} (back)`, lat: stay.hotel.latitude, lon: stay.hotel.longitude, tone: 'hotel' })
    }
  }

  const pickCentre = place ?? (stay && typeof stay.hotel.latitude === 'number'
    ? { lat: stay.hotel.latitude, lon: stay.hotel.longitude as number }
    : (cityPlace(own.city) ?? { lat: 47, lon: 18 }))

  const total = (plan.flight?.offer.totalAmount ?? 0) + (plan.hotel?.hotel.offer.totalAmount ?? 0)
  const currency = plan.flight?.offer.currency ?? plan.hotel?.hotel.offer.currency ?? 'EUR'
  const chosenAnything = Boolean(plan.flight || plan.hotel)
  const toBook = Boolean((plan.flight && !locked.flight) || (plan.hotel && !locked.hotel))
  const numberOf = new Map(blocks.filter((block) => block.kind === 'activity').map((block, at) => [block.id, at + 1]))
  const activityCount = numberOf.size

  return (
    <>
      <PageHeader
        title={own.name?.trim() || `Your package to ${own.city}`}
        subtitle={`${formatDate(own.startDate)} – ${formatDate(own.endDate)} · ${own.travelers} traveller${own.travelers === 1 ? '' : 's'}`}
      />

      {outside ? (
        <p className="planner-warning" role="status">
          The flight you chose leaves on {outside.join(', ')}, which is not one of the days of this package ({days[0]} to {days[days.length - 1]}).
          Change the dates above, or choose another flight.
        </p>
      ) : null}
      <nav className="planner-days" aria-label="Days">
        {days.map((value, index) => {
          const label = dayLabel(value)
          const has = flightSlicesOn(plan, value).length > 0 || stayOn(plan, value) || own.activities.some((item) => item.day === value)
          return (
            <button
              key={value}
              type="button"
              className={`planner-days__day${index === active ? ' planner-days__day--active' : ''}`}
              aria-pressed={index === active}
              aria-label={`Day ${index + 1}, ${label.weekday} ${label.date}`}
              onClick={() => setActive(index)}
            >
              <strong>Day {index + 1}</strong>
              <span>
                {label.weekday} {label.date}
              </span>
              {has ? <i className="planner-days__dot" aria-hidden="true" /> : null}
            </button>
          )
        })}
      </nav>

      <div className="planner">
        <section className="planner__plan" aria-label={`Plan of day ${active + 1}`}>
          <h2>
            Day {active + 1} · {formatDate(day)}
          </h2>

          <div className="planner-adds">
            {slices.length === 0 && !locked.flight ? (
              <Link to={flightHref()} className="planner-add-btn planner-add-btn--flight">
                + Choose a flight
              </Link>
            ) : null}
            {!stay && !locked.hotel ? (
              <Link to={stayHref()} className="planner-add-btn planner-add-btn--stay">
                + Choose a stay
              </Link>
            ) : null}
          </div>

          {blocks.length === 0 ? <p className="planner__empty">Nothing planned on this day yet.</p> : null}

          <ol className="planner-blocks">
            {blocks.map((block, index) => {
              return (
                <li
                  key={block.id}
                  className={`planner-block planner-block--${block.kind}${over === block.id ? ' planner-block--over' : ''}${dragged === block.id ? ' planner-block--drag' : ''}`}
                  draggable
                  onDragStart={() => setDragged(block.id)}
                  onDragEnd={() => {
                    setDragged(null)
                    setOver(null)
                  }}
                  onDragOver={(event) => {
                    event.preventDefault()
                    setOver(block.id)
                  }}
                  onDrop={(event) => {
                    event.preventDefault()
                    drop(block.id)
                  }}
                >
                  <span className="planner-block__grip" aria-hidden="true">
                    ⠿
                  </span>
                  <div className="planner-block__body">
                    <p className="planner-block__kind">
                      {block.kind === 'activity' ? <b className="planner-block__no">{numberOf.get(block.id)}</b> : null}
                      {block.kind === 'stay' && stay && stay.stay.checkIn === day ? 'Check-in' : KIND_LABEL[block.kind]}
                    </p>
                    {block.kind === 'flight' && plan.flight ? (
                      <div className="pcard">
                        <div className="pcard__head">
                          <strong className="pcard__title">{plan.flight.offer.airlineName}</strong>
                          <span className="pcard__price">{money(plan.flight.offer.totalAmount, plan.flight.offer.currency, 2)}</span>
                        </div>
                        <p className="pcard__sub">
                          {plan.flight.travelers} traveller{plan.flight.travelers === 1 ? '' : 's'} ·{' '}
                          {plan.flight.offer.slices.length > 1 ? 'Two-way' : 'One way'}
                          {locked.flight ? <span className="pkg-chip pkg-chip--paid">Booked</span> : null}
                        </p>
                        {slices.map((slice, at) => (
                          <SliceLine key={at} slice={slice} showDay />
                        ))}
                        {locked.flight ? (
                          <p className="planner-block__place">Booked. Cancel the booking below to change it.</p>
                        ) : (
                          <div className="summary-card__actions">
                            <Link to={flightHref()} className="btn btn--secondary btn--sm">
                              Change flight
                            </Link>
                            <button type="button" className="btn btn--secondary btn--sm" onClick={() => dropPart('flight')}>
                              Remove
                            </button>
                          </div>
                        )}
                      </div>
                    ) : null}
                    {block.kind === 'stay' && stay ? (
                      <div className={`pcard${stay.hotel.thumbnailUrl || stay.hotel.mainPhotoUrl ? ' pcard--photo' : ''}`}>
                        {stay.hotel.thumbnailUrl || stay.hotel.mainPhotoUrl ? (
                          <img
                            className="pcard__photo"
                            src={(stay.hotel.thumbnailUrl ?? stay.hotel.mainPhotoUrl) as string}
                            alt=""
                            loading="lazy"
                          />
                        ) : null}
                        <div className="pcard__main">
                          <div className="pcard__head">
                            <strong className="pcard__title">{stay.hotel.name}</strong>
                            <span className="pcard__price">{money(stay.hotel.offer.totalAmount, stay.hotel.offer.currency, 2)}</span>
                          </div>
                          <p className="pcard__sub">
                            {stay.hotel.stars ? `${'★'.repeat(Math.round(stay.hotel.stars))} · ` : ''}
                            {[stay.hotel.address, stay.hotel.city].filter(Boolean).join(', ')}
                            {locked.hotel ? <span className="pkg-chip pkg-chip--paid">Booked</span> : null}
                          </p>
                          <p className="pcard__sub">
                            Night {Math.max(1, daysOf(stay.stay.checkIn, day).length)} of{' '}
                            {Math.max(1, daysOf(stay.stay.checkIn, stay.stay.checkOut).length - 1)} · {stay.hotel.offer.roomName} ·{' '}
                            {money(stay.hotel.offer.nightlyAmount, stay.hotel.offer.currency, 2)} a night
                            {stay.hotel.offer.refundable ? ' · free cancellation' : ''}
                          </p>
                          {locked.hotel ? (
                            <p className="planner-block__place">Booked. Cancel the booking below to change it.</p>
                          ) : (
                            <div className="summary-card__actions">
                              <Link to={stayHref()} className="btn btn--secondary btn--sm">
                                Change stay
                              </Link>
                              <button type="button" className="btn btn--secondary btn--sm" onClick={() => dropPart('hotel')}>
                                Remove
                              </button>
                            </div>
                          )}
                        </div>
                      </div>
                    ) : null}
                    {block.kind === 'checkout' && leaving ? (
                      <div className="pcard">
                        <div className="pcard__head">
                          <strong className="pcard__title">{leaving.hotel.name}</strong>
                        </div>
                        <p className="pcard__sub">
                          {[leaving.hotel.address, leaving.hotel.city].filter(Boolean).join(', ')}
                          {locked.hotel ? <span className="pkg-chip pkg-chip--paid">Booked</span> : null}
                        </p>
                        <p className="pcard__sub">Check out and leave the room today.</p>
                      </div>
                    ) : null}
                    {block.kind === 'activity' && block.activity ? (
                      <>
                        <p>
                          {block.activity.time ? <time>{block.activity.time} </time> : null}
                          <strong>{block.activity.title}</strong>
                        </p>
                        <p className="planner-block__place">
                          {typeof block.activity.lat === 'number' ? 'On the map' : 'No place: not on the map'}
                        </p>
                        {block.activity.photos?.length ? (
                          <div className="planner-photos">
                            {block.activity.photos.map((url) => (
                              <img key={url} src={assetUrl(url)} alt={`Photo of ${block.activity?.title}`} loading="lazy" />
                            ))}
                          </div>
                        ) : null}
                        <div className="summary-card__actions">
                          <button
                            type="button"
                            className="btn btn--secondary btn--sm"
                            aria-label={`Remove ${block.activity.title}`}
                            onClick={() => update({ ...own, activities: own.activities.filter((item) => item.id !== block.activity?.id) })}
                          >
                            Remove
                          </button>
                          <PictureUpload
                            scope="user"
                            label={`Add a photo to ${block.activity.title}`}
                            onUploaded={(url) =>
                              update({
                                ...own,
                                activities: own.activities.map((item) =>
                                  item.id === block.activity?.id ? { ...item, photos: [...(item.photos ?? []), url] } : item,
                                ),
                              })
                            }
                          />
                        </div>
                      </>
                    ) : null}
                  </div>
                  <span className="planner-block__moves">
                    <button type="button" aria-label={`Move ${KIND_LABEL[block.kind]} up`} disabled={index === 0} onClick={() => shift(block.id, -1)}>
                      ↑
                    </button>
                    <button
                      type="button"
                      aria-label={`Move ${KIND_LABEL[block.kind]} down`}
                      disabled={index === blocks.length - 1}
                      onClick={() => shift(block.id, 1)}
                    >
                      ↓
                    </button>
                  </span>
                </li>
              )
            })}
          </ol>
          {blocks.length > 1 ? (
            <div
              className={`planner-end${over === '__end' ? ' planner-block--over' : ''}`}
              onDragOver={(event) => {
                event.preventDefault()
                setOver('__end')
              }}
              onDrop={(event) => {
                event.preventDefault()
                drop(null)
              }}
            >
              Drop here to put it last
            </div>
          ) : null}

          <form className="planner-form" onSubmit={addActivity}>
            <h3>Add a thing to do</h3>
            <div className="planner-form__row">
              <Input aria-label="Activity" placeholder="Museum, dinner, walk…" value={title} onChange={(event) => setTitle(event.target.value)} />
              <Input aria-label="Time" type="time" value={time} onChange={(event) => setTime(event.target.value)} />
            </div>
            <div className="planner-form__row">
              <Input aria-label="Latitude" placeholder="Latitude" inputMode="decimal" value={lat} onChange={(event) => setLat(event.target.value)} />
              <Input aria-label="Longitude" placeholder="Longitude" inputMode="decimal" value={lon} onChange={(event) => setLon(event.target.value)} />
              <Button type="button" variant="secondary" size="sm" onClick={() => setPicking((value) => !value)}>
                {picking ? 'Close the map' : 'Pick on the map'}
              </Button>
            </div>
            {picking ? (
              <div className="planner-form__map">
                <p>Click the map where it is. You can also type the coordinates above, or leave the place empty.</p>
                <RouteMap
                  pins={place ? [{ id: 'picked', label: title || 'Here', lat: place.lat, lon: place.lon, tone: 'stop', number: activityCount + 1 }] : []}
                  arc={false}
                  center={{ ...pickCentre, zoom: place ? 14 : 12 }}
                  description="Map to pick the place of the activity"
                  height={260}
                  onMapClick={(point) => {
                    setLat(point.lat.toFixed(5))
                    setLon(point.lon.toFixed(5))
                  }}
                />
              </div>
            ) : null}
            <div className="planner-form__row">
              <PictureUpload scope="user" label="Add a photo" onUploaded={(url) => setPhotos((current) => [...current, url])} />
              {photos.length > 0 ? <span className="field__hint">{photos.length} photo{photos.length === 1 ? '' : 's'} added</span> : null}
            </div>
            <Button type="submit">Add to the day</Button>
          </form>
        </section>

        <section className="planner__map" aria-label="Map of the day">
          <ul className="planner-key" aria-label="Map key">
            <li>
              <i className="planner-key__dot planner-key__dot--hotel" /> Stay
            </li>
            <li>
              <i className="planner-key__dot planner-key__dot--airport" /> Airport
            </li>
            <li>
              <i className="planner-key__dot planner-key__dot--stop" /> Things to do, in order
            </li>
          </ul>
          {stops.length > 0 ? (
            <StopsMap stops={stops} description={`Map of day ${active + 1}`} height={440} />
          ) : (
            <p className="planner__map-empty">The places of this day show here: the stay, the airport and the things to do that have a place.</p>
          )}
        </section>
      </div>

      <div className="planner__bar">
        <span>
          {chosenAnything ? (
            <>
              Total <strong>{money(total, currency, 2)}</strong>
            </>
          ) : (
            'Choose a flight or a stay to go on.'
          )}
        </span>
        <span className="planner__bar-actions">
          <Button variant="secondary" onClick={keep}>
            {own.savedId ? 'Save changes' : 'Save the package'}
          </Button>
          {own.savedId ? null : (
            <Button
              variant="secondary"
              onClick={() => {
                if (window.confirm('Start the package again?')) {
                  clearPlan()
                  setPlan({})
                  setOwn(null)
                  setActive(0)
                }
              }}
            >
              Start again
            </Button>
          )}
          <Button
            disabled={!chosenAnything || (Boolean(own.savedId) && !toBook)}
            onClick={() => {
              if (!own.savedId) keep()
              navigate(own.savedId ? `/summary?package=${own.savedId}` : '/summary')
            }}
          >
            {own.savedId && !toBook ? 'Everything is booked' : 'Continue to the summary'}
          </Button>
        </span>
      </div>
    </>
  )
}
