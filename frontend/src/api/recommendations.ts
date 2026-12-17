import { api } from './client'

export type Catalog = 'hotels' | 'packages'

interface Recommendation {
  id: number
  personalised: boolean
  score?: number
}

export interface HotelRecommendation extends Recommendation {
  name: string
  source: string
  externalId: string
  city: string
  country: string
  stars?: number
  priceLevel?: number
  thumbnailUrl?: string
  mainPhotoUrl?: string
}

export interface PackageRecommendation extends Recommendation {
  title: string
  destination: string
  durationDays: number
  pricePerPerson: number
  currency: string
}

export function getRecommendations(catalog: Catalog, limit: number) {
  return api.get<HotelRecommendation[] | PackageRecommendation[]>(`/recommendations/${catalog}`, {
    query: { limit },
  })
}
