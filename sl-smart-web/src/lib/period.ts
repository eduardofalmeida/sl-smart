export type DayRange = { from: string; to: string }

export function localDay(date: Date): string {
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}

export function shiftDay(day: string, days: number): string {
  const [year, month, date] = day.split('-').map(Number)
  const value = new Date(year ?? 1970, (month ?? 1) - 1, date ?? 1)
  value.setDate(value.getDate() + days)
  return localDay(value)
}

export function todayRange(): DayRange {
  const today = localDay(new Date())
  return { from: today, to: today }
}

/** Do dia 1º do mês corrente até hoje, no fuso local. */
export function monthToDateRange(now = new Date()): DayRange {
  return { from: localDay(new Date(now.getFullYear(), now.getMonth(), 1)), to: localDay(now) }
}

/** Intervalo imediatamente anterior, com o mesmo número de dias. */
export function previousRange(range: DayRange): DayRange {
  const [fromYear, fromMonth, fromDay] = range.from.split('-').map(Number)
  const [toYear, toMonth, toDay] = range.to.split('-').map(Number)
  const start = new Date(fromYear ?? 1970, (fromMonth ?? 1) - 1, fromDay ?? 1)
  const end = new Date(toYear ?? 1970, (toMonth ?? 1) - 1, toDay ?? 1)
  const days = Math.round((end.getTime() - start.getTime()) / 86_400_000) + 1
  const to = shiftDay(range.from, -1)
  return { from: shiftDay(to, -(days - 1)), to }
}

/** Converte um dia local em instante UTC. `exclusiveEnd` aponta para o dia seguinte, 00:00. */
export function toInstant(day: string, exclusiveEnd: boolean): string {
  const [year, month, date] = day.split('-').map(Number)
  const value = new Date(year ?? 1970, (month ?? 1) - 1, date ?? 1)
  if (exclusiveEnd) value.setDate(value.getDate() + 1)
  return value.toISOString()
}

export function orderedRange(from: string, to: string): DayRange {
  return from <= to ? { from, to } : { from: to, to: from }
}
