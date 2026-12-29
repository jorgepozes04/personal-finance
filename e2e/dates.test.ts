import assert from 'node:assert/strict'
import { test } from 'node:test'
import { flowDates } from './dates.ts'

const cases = [
  ['2027-01-15', '2026-12-01', ['2026-12', '2027-01', '2027-02']],
  ['2027-03-01', '2027-02-01', ['2027-02', '2027-03', '2027-04']],
  ['2027-03-02', '2027-02-01', ['2027-02', '2027-03', '2027-04']],
  ['2027-03-31', '2027-02-01', ['2027-02', '2027-03', '2027-04']],
  ['2028-02-29', '2028-01-01', ['2028-01', '2028-02', '2028-03']],
  ['2026-12-31', '2026-11-01', ['2026-11', '2026-12', '2027-01']],
] as const

for (const [today, purchasedOn, months] of cases) {
  test(`flow dates for ${today}`, () => {
    assert.deepEqual(flowDates(today), { purchasedOn, months })
  })
}
