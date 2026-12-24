import { Link } from 'react-router-dom'
import { getLandingSlides } from '../../api/landing'
import { isSoldOut, searchPackages, type PackageResponse } from '../../api/packages'
import { assetUrl } from '../../lib/assets'
import { useAsync } from '../../hooks/useAsync'
import { BrandMark, RatingSummary } from '../../components'
import { HeroCarousel } from './HeroCarousel'
import { OriginCountryPicker } from '../packages/OriginCountryPicker'
import { packagesFrom, useOriginCountry } from '../../lib/origin-country'
import { LANDING_SLIDES, type LandingSlide, destinationCode, destinationPhoto } from './landing-content'
import { countryOf } from '../packages/destinations'
import { PackagePrice } from '../packages/PackagePrice'

const FEATURED_COUNT = 4

function nights(packageItem: PackageResponse): number {
  if (packageItem.hotels && packageItem.hotels.length > 0) {
    return packageItem.hotels.reduce((total, hotel) => total + hotel.nights, 0)
  }
  return Math.max(0, packageItem.durationDays - 1)
}

/** "Flight · Hotel · 3 things to do": what the package holds, in the words of the package page. */
function includes(packageItem: PackageResponse): string {
  const flights = packageItem.flights?.length ?? (packageItem.flightOrigin ? 1 : 0)
  const hotels = packageItem.hotels?.length ?? 0
  const activities = packageItem.activities?.length ?? 0
  return [
    flights > 0 ? 'Flight' : '',
    hotels > 0 ? (hotels === 1 ? 'Hotel' : `${hotels} hotels`) : '',
    activities > 0 ? `${activities} thing${activities === 1 ? '' : 's'} to do` : '',
  ]
    .filter(Boolean)
    .join(' · ')
}

function PackageCard({ packageItem, large = false }: { packageItem: PackageResponse; large?: boolean }) {
  const photo = packageItem.coverImageUrl ? assetUrl(packageItem.coverImageUrl) : destinationPhoto(packageItem.destination)
  const count = nights(packageItem)
  const discount = packageItem.discountPercent && packageItem.discountPercent > 0 ? packageItem.discountPercent : null
  const rating = packageItem.ourRating?.count ? packageItem.ourRating : null
  return (
    <li className={`landing-package${large ? ' landing-package--large' : ''}`}>
      <Link className="landing-package__link" to={`/packages/${packageItem.id}`}>
        {photo ? (
          <img className="landing-package__photo" src={photo} alt="" />
        ) : (
          <span className="landing-package__tile" aria-hidden="true">
            {destinationCode(packageItem.destination)}
          </span>
        )}
        <span className="landing-package__tags">
          {count > 0 ? <span className="landing-package__tag">{`${count} night${count === 1 ? '' : 's'}`}</span> : null}
          {discount ? <span className="landing-package__tag landing-package__tag--deal">{discount}% off</span> : null}
        </span>
        <span className="landing-package__body">
          <span className="landing-package__where">{packageItem.destination}</span>
          <span className="landing-package__title">{packageItem.title}</span>
          {includes(packageItem) ? <span className="landing-package__includes">{includes(packageItem)}</span> : null}
          <span className="landing-package__foot">
            <PackagePrice packageItem={packageItem} />
            {rating ? <RatingSummary average={rating.average} count={rating.count} /> : null}
            <span className="landing-package__go" aria-hidden="true">
              <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2.2">
                <path d="M5 12h14M13 6l6 6-6 6" strokeLinecap="round" strokeLinejoin="round" />
              </svg>
            </span>
          </span>
        </span>
      </Link>
    </li>
  )
}

export function PackageRow({
  id,
  title,
  items,
  wide = false,
  total,
  totalSuffix = ' on sale',
}: {
  id: string
  title: string
  items: PackageResponse[]
  wide?: boolean
  /** How many packages there are in all; with it the row ends in a "see them all" tile. */
  total?: number
  /** Said after the count in the "see them all" tile. */
  totalSuffix?: string
}) {
  // the first card is twice as big when there are enough cards to fill the grid around it
  const bento = !wide && total !== undefined && items.length >= FEATURED_COUNT
  return (
    <section className="landing-section" aria-labelledby={id}>
      <div className="landing-section__head">
        <h2 id={id}>{title}</h2>
        <Link to="/packages">All packages</Link>
      </div>
      <ul className={`landing-packages${wide ? ' landing-packages--wide' : ''}${bento ? ' landing-packages--bento' : ''}`}>
        {items.map((packageItem, index) => (
          <PackageCard key={packageItem.id} packageItem={packageItem} large={bento && index === 0} />
        ))}
        {total !== undefined ? (
          <li className="landing-all">
            <span className="landing-all__count">{`${total} package${total === 1 ? '' : 's'}${totalSuffix}`}</span>
            <span className="landing-all__title">See them all</span>
            <Link className="btn btn--accent" to="/packages">
              All packages
            </Link>
          </li>
        ) : null}
      </ul>
    </section>
  )
}

/** The best rated package, offered in the small photo tile next to the first slide. */
function topRated(packages: PackageResponse[]): PackageResponse | null {
  const rated = packages.filter((item) => item.ourRating?.count)
  const pool = rated.length > 0 ? rated : packages
  return (
    [...pool].sort((first, second) => (second.ourRating?.average ?? 0) - (first.ourRating?.average ?? 0))[0] ?? null
  )
}

function FeaturedTile({ packageItem }: { packageItem: PackageResponse }) {
  const photo = packageItem.coverImageUrl ? assetUrl(packageItem.coverImageUrl) : destinationPhoto(packageItem.destination)
  const count = nights(packageItem)
  return (
    <Link className="landing-feature" to={`/packages/${packageItem.id}`}>
      {photo ? <img className="landing-feature__photo" src={photo} alt="" /> : null}
      <span className="landing-feature__body">
        <span className="landing-feature__label">Top rated</span>
        <span className="landing-feature__city">{packageItem.destination}</span>
        <span className="landing-feature__meta">
          {[count > 0 ? `${count} nights` : '', `from ${packageItem.currency} ${packageItem.pricePerPerson}`]
            .filter(Boolean)
            .join(' · ')}
        </span>
      </span>
      <span className="landing-package__go" aria-hidden="true">
        <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2.2">
          <path d="M5 12h14M13 6l6 6-6 6" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </span>
    </Link>
  )
}

function LoginTile() {
  return (
    <section className="landing-login" aria-labelledby="landing-login">
      <div>
        <h2 id="landing-login">Ready to go somewhere?</h2>
        <p>Log in to book flights, stays and packages, and to plan your trips.</p>
      </div>
      <div className="landing-login__actions">
        <Link className="btn btn--primary btn--lg" to="/login">
          Log in
        </Link>
        <Link className="btn btn--secondary btn--lg" to="/register">
          Create account
        </Link>
      </div>
    </section>
  )
}

/** One round photo and the name of each city that has a package; a click opens the package list for it. */
function WhereTo({ packages }: { packages: PackageResponse[] }) {
  const cities = [...new Map(packages.map((item) => [item.destination, item])).values()].slice(0, 8)
  if (cities.length === 0) return null
  return (
    <nav className="landing-where" aria-label="Where to">
      <h2 className="landing-where__title">Where to?</h2>
      <ul>
        {cities.map((item) => {
          const photo = destinationPhoto(item.destination)
          return (
            <li key={item.destination}>
              <Link to={`/packages?destination=${encodeURIComponent(item.destination)}`}>
                {photo ? (
                  <img src={photo} alt="" />
                ) : (
                  <span className="landing-where__code" aria-hidden="true">
                    {destinationCode(item.destination).slice(0, 2)}
                  </span>
                )}
                <span>{item.destination}</span>
                {countryOf(item.destination) ? (
                  <span className="visually-hidden">{`, ${countryOf(item.destination)}`}</span>
                ) : null}
              </Link>
            </li>
          )
        })}
      </ul>
    </nav>
  )
}

function HowItWorks() {
  const steps = [
    { title: 'Choose a package', text: 'A flight, a hotel and things to do, already put together by us.' },
    { title: 'Pick a departure', text: 'See the dates, the seats left and the price for your travellers.' },
    { title: 'Log in and book', text: 'Pay once. Your trip and your tickets wait in My bookings.' },
  ]
  return (
    <section className="landing-how" aria-labelledby="landing-how">
      <h2 id="landing-how">How a package works</h2>
      <ol>
        {steps.map((step) => (
          <li key={step.title}>
            <h3>{step.title}</h3>
            <p>{step.text}</p>
          </li>
        ))}
      </ol>
    </section>
  )
}

function PlanYourOwn() {
  return (
    <section className="landing-own" aria-labelledby="landing-own">
      <div>
        <h2 id="landing-own">Or plan your own trip</h2>
        <p>Pick a flight and a stay yourself, then add your own activities day by day in the trip planner.</p>
      </div>
      <Link className="btn btn--primary btn--lg" to="/trips">
        Open the planner
      </Link>
    </section>
  )
}

function LandingFooter() {
  return (
    <footer className="landing-footer">
      <p>
        <BrandMark className="landing-footer__mark" />
        <strong>Shahrud</strong> · Student project, sample data
      </p>
      <nav aria-label="Footer">
        <Link to="/packages">Packages</Link>
        <Link to="/login">Log in</Link>
        <Link to="/register">Create account</Link>
      </nav>
    </footer>
  )
}

/** Shown in the place of the slides while they load, and when an admin removed every slide. */
function HeroPlaceholder({ loading }: { loading: boolean }) {
  return (
    <section className="hero-carousel hero-carousel--empty" aria-label="Welcome" aria-busy={loading}>
      {loading ? null : (
        <div className="hero-slide__body">
          <h2 className="hero-slide__title">Flights, stays and trips in one place</h2>
          <p className="hero-slide__text">Search a flight, pick a stay or take a ready-made package.</p>
          <Link className="btn btn--accent btn--lg" to="/packages">
            See the packages
          </Link>
        </div>
      )}
    </section>
  )
}

/** The opening page of a visitor who is not signed in. */
export function LandingPage() {
  const packages = useAsync(() => searchPackages(), [])
  // null when the slides could not be loaded; then the built-in ones are shown so the page is never bare
  const written = useAsync(() => getLandingSlides().catch(() => null), [])
  const usable = (written.data ?? []).filter((slide) => typeof slide.imageUrl === 'string' && typeof slide.title === 'string')
  const slides: LandingSlide[] = written.loading
    ? []
    : written.data === null || written.data === undefined
      ? LANDING_SLIDES
      : usable.map((slide) => ({
          id: `slide-${slide.id}`,
          badge: slide.badge ?? '',
          title: slide.title,
          text: slide.body ?? '',
          image: assetUrl(slide.imageUrl),
          imageAlt: slide.imageAlt || slide.title,
          ctaLabel: slide.ctaLabel || 'Log in to start',
          ctaTo: slide.ctaLink || '/login',
        }))
  const [fromCountry] = useOriginCountry()
  const everything = packages.data ?? []
  const { items: all, none: noneFrom } = packagesFrom(everything, fromCountry)
  // a sold out package is not offered here
  const offered = all.filter((item) => !isSoldOut(item))
  // the admin's pick comes first; without one the best rated package is shown
  const featured = offered.find((item) => item.featured) ?? topRated(offered)
  // packages with a discount get a row of their own above the rest
  const deals = offered.filter((item) => (item.discountPercent ?? 0) > 0).slice(0, 2)
  const regular = offered.filter((item) => !((item.discountPercent ?? 0) > 0))

  return (
    <div className="landing">
      <h1 className="visually-hidden">Flights, stays and trips in one place</h1>
      <div className={`landing-hero${featured ? '' : ' landing-hero--alone'}`}>
        {slides.length > 0 ? <HeroCarousel slides={slides} /> : <HeroPlaceholder loading={written.loading} />}
        <LoginTile />
        {featured ? <FeaturedTile packageItem={featured} /> : null}
      </div>
      <OriginCountryPicker packages={everything} none={noneFrom && !packages.loading && !packages.error} />
      <WhereTo packages={all} />
      {deals.length > 0 ? <PackageRow id="landing-deals" title="Packages on sale" items={deals} wide /> : null}
      {regular.length > 0 ? (
        <PackageRow
          id="landing-packages"
          title="Packages to go to this winter"
          items={regular.slice(0, FEATURED_COUNT)}
          total={all.length}
        />
      ) : null}
      <HowItWorks />
      <PlanYourOwn />
      <LandingFooter />
    </div>
  )
}
