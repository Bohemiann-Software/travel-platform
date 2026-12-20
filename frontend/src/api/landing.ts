import { api } from './client'

/** A slide of the opening page as the admin wrote it. */
export interface LandingSlideData {
  id: number
  badge: string | null
  title: string
  body: string | null
  imageUrl: string
  imageAlt: string | null
  ctaLabel: string | null
  ctaLink: string | null
  displayOrder: number
  active: boolean
}

export type LandingSlideInput = Omit<LandingSlideData, 'id'>

export const getLandingSlides = () => api.get<LandingSlideData[]>('/landing/slides', { auth: false })
export const getAllSlides = () => api.get<LandingSlideData[]>('/admin/slides')
export const createSlide = (input: LandingSlideInput) => api.post<LandingSlideData>('/admin/slides', input)
export const updateSlide = (id: number, input: LandingSlideInput) => api.put<LandingSlideData>(`/admin/slides/${id}`, input)
export const deleteSlide = (id: number) => api.delete<void>(`/admin/slides/${id}`)
