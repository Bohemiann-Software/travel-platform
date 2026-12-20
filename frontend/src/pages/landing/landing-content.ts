import auroraLofoten from '../../assets/landing/aurora-lofoten.jpg'
import cairo from '../../assets/landing/cairo.jpg'
import istanbul from '../../assets/landing/istanbul.jpg'
import lisbon from '../../assets/landing/lisbon.jpg'
import salzburg from '../../assets/landing/salzburg.jpg'
import tromso from '../../assets/landing/tromso.jpg'

/**
 * What the opening page of a signed-out visitor shows. The slides are fixed here for now; the plan is that an
 * administrator chooses the photo, title and text of each slide, and this list is then read from the backend.
 * The photos are sample photos for the design only.
 */
export interface LandingSlide {
  id: string
  badge: string
  title: string
  text: string
  image: string
  /** What the photo shows, for people who cannot see it. */
  imageAlt: string
  ctaLabel: string
  /** Visitors are sent to log in; they book only after signing in. */
  ctaTo: string
}

export const LANDING_SLIDES: LandingSlide[] = [
  {
    id: 'flight-and-stay',
    badge: 'Flight + stay',
    title: 'Book the flight and the hotel in one go',
    text: 'Pick a place, pick your dates. We show the flight, the stay and the distance from the airport to your bed on one map.',
    image: auroraLofoten,
    imageAlt: 'Red fishing huts on the rocks of the Lofoten islands under the northern lights',
    ctaLabel: 'Log in to start',
    ctaTo: '/login',
  },
  {
    id: 'istanbul',
    badge: 'City break',
    title: 'Istanbul in a long weekend',
    text: 'Fly in on Friday, sleep close to the water and be home on Monday. Compare stays by how far they are from the airport.',
    image: istanbul,
    imageAlt: 'The Bosphorus and the old city of Istanbul at sunset',
    ctaLabel: 'Log in to book a stay',
    ctaTo: '/login',
  },
  {
    id: 'lisbon',
    badge: 'Ready-made trips',
    title: 'Lisbon, planned for you',
    text: 'A flight, a hotel and the things worth doing, put together by us. Choose a departure and book it once.',
    image: lisbon,
    imageAlt: 'The red roofs of Lisbon above the river Tagus',
    ctaLabel: 'Log in to book a package',
    ctaTo: '/login',
  },
]

/** A sample photo for a package, found by its destination; null when there is none (the card shows a tile). */
const DESTINATION_PHOTOS: Array<{ match: RegExp; image: string }> = [
  { match: /istanbul/i, image: istanbul },
  { match: /lisbon|lisboa/i, image: lisbon },
  { match: /cairo|egypt/i, image: cairo },
  { match: /troms|norway|lofoten|oslo/i, image: tromso },
  { match: /salzburg|austria|vienna/i, image: salzburg },
]

export function destinationPhoto(destination: string): string | null {
  return DESTINATION_PHOTOS.find((entry) => entry.match.test(destination))?.image ?? null
}

/** Three letters for the tile of a destination that has no photo, like the airport codes of the design flow. */
export function destinationCode(destination: string): string {
  const letters = destination.normalize('NFD').replace(/[^A-Za-z]/g, '').toUpperCase()
  return letters.slice(0, 3) || 'TRP'
}
