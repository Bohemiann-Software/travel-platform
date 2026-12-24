import type { Booking } from '../../api/bookings'
import type { OwnPackage } from './own-package'
import type { Plan } from './plan-store'

/** A package the traveller put together and kept. It is kept in this browser, one list for each signed-in user. */
export interface SavedPackage {
  id: string
  savedAt: string
  own: OwnPackage
  plan: Plan
  /** The bookings made for its flight and its stay; a part that was never booked has none. */
  bookings: { flight?: number; hotel?: number }
}

const key = (userId: number) => `travel-platform.my-packages.${userId}`

export function listPackages(userId: number): SavedPackage[] {
  try {
    const raw = window.localStorage.getItem(key(userId))
    const found = raw ? (JSON.parse(raw) as SavedPackage[]) : []
    return Array.isArray(found) ? found : []
  } catch {
    return []
  }
}

export function getPackage(userId: number, id: string): SavedPackage | null {
  return listPackages(userId).find((item) => item.id === id) ?? null
}

/** Keeps the package: a new one at the top of the list, or the same one replaced where it stands. */
export function savePackage(userId: number, value: SavedPackage): SavedPackage {
  const next = { ...value, savedAt: new Date().toISOString() }
  const all = listPackages(userId)
  const at = all.findIndex((item) => item.id === next.id)
  if (at === -1) all.unshift(next)
  else all[at] = next
  try {
    window.localStorage.setItem(key(userId), JSON.stringify(all))
  } catch {
    // storage is full or off: the package stays in the page only
  }
  return next
}

export function deletePackage(userId: number, id: string): void {
  try {
    window.localStorage.setItem(key(userId), JSON.stringify(listPackages(userId).filter((item) => item.id !== id)))
  } catch {
    // nothing to delete
  }
}

function writeAll(userId: number, all: SavedPackage[]): void {
  try {
    window.localStorage.setItem(key(userId), JSON.stringify(all))
  } catch {
    // storage is full or off: the change stays in the page only
  }
}

/** Takes the package one place up (by -1) or down (by 1) in the list; the list is kept in the order shown. */
export function movePackage(userId: number, id: string, by: -1 | 1): SavedPackage[] {
  const all = listPackages(userId)
  const at = all.findIndex((item) => item.id === id)
  const to = at + by
  if (at === -1 || to < 0 || to >= all.length) return all
  ;[all[at], all[to]] = [all[to], all[at]]
  writeAll(userId, all)
  return all
}

/** Changes the traveller's own details of a kept package (its name, its cover picture) and leaves the rest as it is. */
export function updateOwn(userId: number, id: string, changes: Partial<Pick<OwnPackage, 'name' | 'coverPhoto'>>): SavedPackage[] {
  const all = listPackages(userId).map((item) => (item.id === id ? { ...item, own: { ...item.own, ...changes } } : item))
  writeAll(userId, all)
  return all
}

export function newPackageId(): string {
  return `pkg-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`
}

export type PartStatus = 'none' | 'pending' | 'paid' | 'expired' | 'cancelled'

export const PART_STATUS_LABEL: Record<PartStatus, string> = {
  none: 'Not booked yet',
  pending: 'Pending payment',
  paid: 'Paid',
  expired: 'Expired',
  cancelled: 'Cancelled',
}

export function partStatus(booking: Booking | undefined): PartStatus {
  if (!booking) return 'none'
  switch (booking.status) {
    case 'PENDING_PAYMENT':
      return 'pending'
    case 'CONFIRMED':
    case 'COMPLETED':
      return 'paid'
    case 'EXPIRED':
      return 'expired'
    default:
      return 'cancelled'
  }
}

/** A part that is waiting for payment or paid cannot be changed in the plan; cancel its booking first. */
export function isLocked(status: PartStatus): boolean {
  return status === 'pending' || status === 'paid'
}
