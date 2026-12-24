import { api } from './client'
import type { BookingItemType, BookingStatus, UserResponse } from './types'

export interface AdminPage<T> {
  items: T[]
  totalPages: number
}
export interface ActivityInput {
  name: string
  city: string
  description: string | null
  durationMinutes: number
  price: number
  currency: string
}
export interface Activity extends ActivityInput {
  id: number
  active: boolean
}
export interface AdminBooking {
  id: number
  bookingNumber: string
  userId: number | null
  userEmail: string | null
  itemType: BookingItemType
  status: BookingStatus
  serviceStartDate: string
  serviceEndDate: string
  totalAmount: number
  currency: string
}
export interface Statistics {
  users: number
  bookings: number
  cancellations: number
  days: { date: string; users: number; bookings: number }[]
  paymentsAvailable: boolean
  revenue: { amount: number; currency: string }[]
}
export interface Review {
  id: number
  userId: number | null
  rating: number
  comment: string
}
export interface Refund {
  id: number
  bookingId: number
  amount: number
  currency: string
}
interface ModuleRows<T> {
  available: boolean
  page: AdminPage<T>
}

const paged = <T>(path: string, page: number) => api.get<T>(path, { query: { page } })

export const adminApi = {
  activities: (page: number) => paged<AdminPage<Activity>>('/admin/activities', page),
  createActivity: (input: ActivityInput) => api.post<Activity>('/admin/activities', input),
  editActivity: (id: number, input: ActivityInput) =>
    api.put<Activity>(`/admin/activities/${id}`, input),
  deactivateActivity: (id: number) => api.delete<void>(`/admin/activities/${id}`),
  users: (page: number, search = '') =>
    api.get<AdminPage<UserResponse>>('/admin/users', { query: { page, search: search.trim() || undefined } }),
  deleteUser: (id: number) => api.delete<void>(`/admin/users/${id}`),
  setUserActive: (id: number, active: boolean) =>
    api.patch<UserResponse>(`/admin/users/${id}`, { active }),
  bookings: (page: number, search = '', email = '') =>
    api.get<AdminPage<AdminBooking>>('/admin/bookings', {
      query: { page, search: search.trim() || undefined, email: email.trim() || undefined },
    }),
  cancelBooking: (id: number) => api.post<void>(`/admin/bookings/${id}/cancel`),
  completeBooking: (id: number) => api.post<void>(`/admin/bookings/${id}/complete`),
  statistics: () => api.get<Statistics>('/admin/statistics'),
  reviews: (page: number) => paged<ModuleRows<Review>>('/admin/reviews', page),
  deleteReview: (id: number) => api.delete(`/reviews/${id}`),
  refunds: (page: number) =>
    paged<ModuleRows<Refund> & { retryAvailable: boolean }>('/admin/refunds', page),
  retryRefund: (id: number) => api.post<void>(`/admin/refunds/${id}/retry`),
}
