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

/** PUT replaces the full selection, including fields the traveler has cleared. */
export function savePreferences(preferences: TravelPreferences) {
  return api.put<TravelPreferences>(path, preferences)
}
