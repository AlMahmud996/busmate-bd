// Bangladesh has no daylight saving time, so Asia/Dhaka is always UTC+6.
const TIME_ZONE = 'Asia/Dhaka'

const timeFormat = new Intl.DateTimeFormat('en-GB', {
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
  timeZone: TIME_ZONE,
})

const dayFormat = new Intl.DateTimeFormat('en-GB', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  timeZone: TIME_ZONE,
})

export function formatTime(iso: string): string {
  return timeFormat.format(new Date(iso))
}

export function formatDay(iso: string): string {
  return dayFormat.format(new Date(iso))
}

/** Today's date in Dhaka as YYYY-MM-DD, the format of a date input. */
export function todayInDhaka(): string {
  return new Date().toLocaleDateString('en-CA', { timeZone: TIME_ZONE })
}

/** Money arrives as a decimal string such as "1250.00" (docs/api/conventions.md, section 2). */
export function formatTaka(amount: string): string {
  return '৳' + Number(amount).toLocaleString('en-US', { maximumFractionDigits: 0 })
}

/** Multiplies in whole paisa, so no floating point error can creep into a total. */
export function multiplyMoney(amount: string, times: number): string {
  const paisa = Math.round(Number(amount) * 100) * times
  return (paisa / 100).toFixed(2)
}

export function formatCountdown(milliseconds: number): string {
  const total = Math.max(0, Math.ceil(milliseconds / 1000))
  const minutes = Math.floor(total / 60)
  const seconds = total % 60
  return `${minutes}:${String(seconds).padStart(2, '0')}`
}
