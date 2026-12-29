export type FlowDates = {
  purchasedOn: string
  // The previous, current and next month, as yyyy-MM.
  months: [string, string, string]
}

// The dates of the acceptance flow, so it can run on any day. `today` is yyyy-MM-dd.
export function flowDates(today: string): FlowDates {
  const [year, month] = today.split('-').map(Number)
  // Date.UTC carries a month out of range into the neighbouring year.
  const shifted = (offset: number) => new Date(Date.UTC(year, month - 1 + offset, 1)).toISOString().slice(0, 7)
  const previous = shifted(-1)
  return { purchasedOn: `${previous}-01`, months: [previous, shifted(0), shifted(1)] }
}
