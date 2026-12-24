import { api } from './client'
import type { AmenityCode, TravelStyle } from './types'

export interface TravelPreferences {
  budgetLevel: number | null
  travelStyle: TravelStyle | null
  preferredCities: string[]
  preferredAmenities: AmenityCode[]
}

const path = '/users/me/preferences'

export function getPreferences() {
  return api.get<TravelPreferences>(path)
}

/** The cities the backend accepts as a preferred city. */
export function getPreferenceCities() {
  return api.get<string[]>(`${path}/cities`)
}

/** PUT replaces the full selection, including fields the traveler has cleared. */
export function savePreferences(preferences: TravelPreferences) {
  return api.put<TravelPreferences>(path, preferences)
}
