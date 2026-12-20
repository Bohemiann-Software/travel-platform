import type { LatLon } from '../../lib/geo'

/**
 * Where the airports of the search box are. The backend sends the airport list without coordinates, so the maps
 * read them from here, keyed by IATA code. The list mirrors `backend/src/main/resources/data/airports.json`.
 */
export interface AirportPlace extends LatLon {
  city: string
}

export const AIRPORT_PLACES: Record<string, AirportPlace> = {
  IST: { city: 'Istanbul', lat: 41.2753, lon: 28.7519 },
  SAW: { city: 'Istanbul', lat: 40.8986, lon: 29.3092 },
  ESB: { city: 'Ankara', lat: 40.1281, lon: 32.9951 },
  ADB: { city: 'İzmir', lat: 38.2924, lon: 27.157 },
  AYT: { city: 'Antalya', lat: 36.8987, lon: 30.8005 },
  DLM: { city: 'Dalaman', lat: 36.7131, lon: 28.7925 },
  BJV: { city: 'Bodrum', lat: 37.2506, lon: 27.6643 },
  TZX: { city: 'Trabzon', lat: 40.9951, lon: 39.7897 },
  LHR: { city: 'London', lat: 51.47, lon: -0.4543 },
  LGW: { city: 'London', lat: 51.1537, lon: -0.1821 },
  STN: { city: 'London', lat: 51.886, lon: 0.2389 },
  MAN: { city: 'Manchester', lat: 53.3537, lon: -2.275 },
  EDI: { city: 'Edinburgh', lat: 55.95, lon: -3.3725 },
  DUB: { city: 'Dublin', lat: 53.4264, lon: -6.2499 },
  CDG: { city: 'Paris', lat: 49.0097, lon: 2.5479 },
  ORY: { city: 'Paris', lat: 48.7233, lon: 2.3794 },
  FRA: { city: 'Frankfurt', lat: 50.0379, lon: 8.5622 },
  MUC: { city: 'Munich', lat: 48.3538, lon: 11.7861 },
  BER: { city: 'Berlin', lat: 52.3667, lon: 13.5033 },
  DUS: { city: 'Düsseldorf', lat: 51.2895, lon: 6.7668 },
  HAM: { city: 'Hamburg', lat: 53.6304, lon: 9.9882 },
  AMS: { city: 'Amsterdam', lat: 52.3105, lon: 4.7683 },
  BRU: { city: 'Brussels', lat: 50.901, lon: 4.4844 },
  ZRH: { city: 'Zurich', lat: 47.4647, lon: 8.5492 },
  GVA: { city: 'Geneva', lat: 46.2381, lon: 6.1089 },
  VIE: { city: 'Vienna', lat: 48.1103, lon: 16.5697 },
  MAD: { city: 'Madrid', lat: 40.4983, lon: -3.5676 },
  BCN: { city: 'Barcelona', lat: 41.2974, lon: 2.0833 },
  AGP: { city: 'Málaga', lat: 36.6749, lon: -4.4991 },
  PMI: { city: 'Palma', lat: 39.5517, lon: 2.7388 },
  LIS: { city: 'Lisbon', lat: 38.7742, lon: -9.1342 },
  OPO: { city: 'Porto', lat: 41.2481, lon: -8.6814 },
  FCO: { city: 'Rome', lat: 41.8003, lon: 12.2389 },
  MXP: { city: 'Milan', lat: 45.6306, lon: 8.7281 },
  VCE: { city: 'Venice', lat: 45.5053, lon: 12.3519 },
  NAP: { city: 'Naples', lat: 40.886, lon: 14.2908 },
  ATH: { city: 'Athens', lat: 37.9364, lon: 23.9445 },
  CPH: { city: 'Copenhagen', lat: 55.618, lon: 12.6508 },
  ARN: { city: 'Stockholm', lat: 59.6519, lon: 17.9186 },
  OSL: { city: 'Oslo', lat: 60.1976, lon: 11.1004 },
  HEL: { city: 'Helsinki', lat: 60.3172, lon: 24.9633 },
  WAW: { city: 'Warsaw', lat: 52.1657, lon: 20.9671 },
  PRG: { city: 'Prague', lat: 50.1008, lon: 14.26 },
  BUD: { city: 'Budapest', lat: 47.4369, lon: 19.2556 },
  OTP: { city: 'Bucharest', lat: 44.5711, lon: 26.085 },
  SOF: { city: 'Sofia', lat: 42.6967, lon: 23.4114 },
  BEG: { city: 'Belgrade', lat: 44.8184, lon: 20.3091 },
  ZAG: { city: 'Zagreb', lat: 45.7429, lon: 16.0688 },
  KEF: { city: 'Reykjavik', lat: 63.985, lon: -22.6056 },
  DXB: { city: 'Dubai', lat: 25.2532, lon: 55.3657 },
  AUH: { city: 'Abu Dhabi', lat: 24.433, lon: 54.6511 },
  DOH: { city: 'Doha', lat: 25.2731, lon: 51.6081 },
  CAI: { city: 'Cairo', lat: 30.1219, lon: 31.4056 },
  JFK: { city: 'New York', lat: 40.6413, lon: -73.7781 },
  EWR: { city: 'Newark', lat: 40.6895, lon: -74.1745 },
  LAX: { city: 'Los Angeles', lat: 33.9416, lon: -118.4085 },
  SFO: { city: 'San Francisco', lat: 37.6213, lon: -122.379 },
  ORD: { city: 'Chicago', lat: 41.9742, lon: -87.9073 },
  YYZ: { city: 'Toronto', lat: 43.6777, lon: -79.6248 },
  NRT: { city: 'Tokyo', lat: 35.772, lon: 140.3929 },
  ICN: { city: 'Seoul', lat: 37.4602, lon: 126.4407 },
  SIN: { city: 'Singapore', lat: 1.3644, lon: 103.9915 },
  BKK: { city: 'Bangkok', lat: 13.69, lon: 100.7501 },
  DEL: { city: 'Delhi', lat: 28.5562, lon: 77.1 },
}

export function airportPlace(code: string): AirportPlace | null {
  return AIRPORT_PLACES[code.trim().toUpperCase()] ?? null
}

const fold = (text: string) =>
  text
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()

/** The centre of a city for the hotel map, taken from the airport that serves it. */
export function cityPlace(city: string): AirportPlace | null {
  const wanted = fold(city)
  if (!wanted) return null
  return Object.values(AIRPORT_PLACES).find((place) => fold(place.city) === wanted) ?? null
}

/** The first airport that serves a city, as a code with its place; the hotel pages measure from it. */
export function airportOfCity(city: string): (AirportPlace & { code: string }) | null {
  const wanted = fold(city)
  if (!wanted) return null
  const entry = Object.entries(AIRPORT_PLACES).find(([, place]) => fold(place.city) === wanted)
  return entry ? { code: entry[0], ...entry[1] } : null
}

const CITY_COUNTRY: Record<string, string> = {
  TR: 'Istanbul,Ankara,İzmir,Antalya,Dalaman,Bodrum,Trabzon',
  GB: 'London,Manchester,Edinburgh',
  IE: 'Dublin',
  FR: 'Paris',
  DE: 'Frankfurt,Munich,Berlin,Düsseldorf,Hamburg',
  NL: 'Amsterdam',
  BE: 'Brussels',
  CH: 'Zurich,Geneva',
  AT: 'Vienna',
  ES: 'Madrid,Barcelona,Málaga,Palma',
  PT: 'Lisbon,Porto',
  IT: 'Rome,Milan,Venice,Naples',
  GR: 'Athens',
  DK: 'Copenhagen',
  SE: 'Stockholm',
  NO: 'Oslo',
  FI: 'Helsinki',
  PL: 'Warsaw',
  CZ: 'Prague',
  HU: 'Budapest',
  RO: 'Bucharest',
  BG: 'Sofia',
  RS: 'Belgrade',
  HR: 'Zagreb',
  IS: 'Reykjavik',
  AE: 'Dubai,Abu Dhabi',
  QA: 'Doha',
  EG: 'Cairo',
  US: 'New York,Newark,Los Angeles,San Francisco,Chicago',
  CA: 'Toronto',
  JP: 'Tokyo',
  KR: 'Seoul',
  SG: 'Singapore',
  TH: 'Bangkok',
  IN: 'Delhi',
}

/** The country code of a city of the airport table, for the hotel search that follows a flight. */
export function countryOfCity(city: string): string | null {
  const wanted = fold(city)
  for (const [code, cities] of Object.entries(CITY_COUNTRY)) {
    if (cities.split(',').some((name) => fold(name) === wanted)) return code
  }
  return null
}
