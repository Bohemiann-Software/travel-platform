import type { FlightOffer, FlightSearchResult } from '../../api/flights'

export function offer(overrides: Partial<FlightOffer> = {}): FlightOffer {
  return {
    offerId: 'off_1',
    source: 'DUFFEL',
    airlineName: 'Turkish Airlines',
    airlineCode: 'TK',
    totalAmount: 400,
    pricePerPassenger: 200,
    currency: 'EUR',
    expiresAt: null,
    totalDurationMinutes: 275,
    stops: 0,
    slices: [
      {
        originCode: 'IST',
        destinationCode: 'LHR',
        departingAt: '2027-01-10T05:30:00Z',
        arrivingAt: '2027-01-10T09:05:00Z',
        departingAtLocal: '2027-01-10T08:30:00',
        arrivingAtLocal: '2027-01-10T09:05:00',
        durationMinutes: 275,
        stops: 0,
        stopAirports: [],
        segments: [
          {
            originCode: 'IST',
            originTimeZone: 'Europe/Istanbul',
            destinationCode: 'LHR',
            destinationTimeZone: 'Europe/London',
            departingAt: '2027-01-10T05:30:00Z',
            arrivingAt: '2027-01-10T09:05:00Z',
            departingAtLocal: '2027-01-10T08:30:00',
            arrivingAtLocal: '2027-01-10T09:05:00',
            carrierName: 'Turkish Airlines',
            carrierCode: 'TK',
            flightNumber: '1979',
            aircraft: 'Airbus A321',
          },
        ],
      },
    ],
    conditions: {
      checkedBags: 1,
      carryOnBags: 1,
      changeAllowed: true,
      changePenalty: 50,
      refundAllowed: false,
      refundPenalty: null,
    },
    ...overrides,
  }
}

export function result(overrides: Partial<FlightSearchResult> = {}): FlightSearchResult {
  return {
    content: [offer()],
    page: 0,
    size: 10,
    totalElements: 1,
    totalPages: 1,
    totalUnfiltered: 1,
    currency: 'EUR',
    dataSource: 'DUFFEL',
    fallbackData: false,
    fetchedAt: null,
    highlights: {
      cheapest: { offerId: 'off_1', pricePerPassenger: 200, durationMinutes: 275 },
      fastest: { offerId: 'off_1', pricePerPassenger: 200, durationMinutes: 275 },
      bestValue: { offerId: 'off_1', pricePerPassenger: 200, durationMinutes: 275 },
    },
    facets: {
      directCount: 1,
      oneStopCount: 0,
      twoOrMoreStopsCount: 0,
      airlines: [{ code: 'TK', name: 'Turkish Airlines', count: 1, cheapestPricePerPassenger: 200 }],
      minPrice: 200,
      maxPrice: 200,
    },
    ...overrides,
  }
}

export function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify({ success: status < 400, message: 'Success', data: body }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}
