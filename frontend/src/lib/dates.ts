/** Local calendar date as YYYY-MM-DD (avoids UTC day-shift near midnight). */
export function localToday(now: Date = new Date()): string {
  const local = new Date(now.getTime())
  local.setMinutes(local.getMinutes() - local.getTimezoneOffset())
  return local.toISOString().slice(0, 10)
}

/** Shifts a YYYY-MM-DD date string by `days` calendar days. */
export function addDays(isoDate: string, days: number): string {
  const value = new Date(`${isoDate}T00:00:00Z`)
  value.setUTCDate(value.getUTCDate() + days)
  return value.toISOString().slice(0, 10)
}
