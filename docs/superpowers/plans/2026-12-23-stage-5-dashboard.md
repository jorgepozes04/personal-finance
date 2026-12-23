# Stage 5: Dashboard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The home page shows, for a chosen month, what comes in, what goes out and the result, planned and done; what is overdue or due soon; how much future invoices already hold; the last 12 months; and expenses by category, card installments included.

**Architecture:** A new backend feature, `dashboard`, only reads. Its repository sums in SQL, across `transactions` and card `installments`, with `JdbcClient`, and answers four small endpoints, so each part of the screen loads and fails on its own. The home page (`/`) becomes the dashboard, with the month in `?mes=` as in `/lancamentos`. Recharts draws the 12-month chart; the category breakdown is a plain HTML list of bars.

**Tech Stack:** Spring Boot 4.2.0, PostgreSQL 18, `JdbcClient`; React, TanStack Query, Vitest; new: `recharts@^3.11.3` and its peer `react-is`.

**Spec:** `docs/superpowers/specs/2026-12-17-personal-finance-design.md`, section "Dashboard", rules 4, 5 and 7 (also ADRs 0003, 0004, 0005 and 0007)

**Issues:** #15 (Tasks 1 and 3), #16 (Tasks 2 and 4).

## Global Constraints

- Code, tables and commits in English (Conventional Commits); UI, API messages and docs in Portuguese.
- Base package `com.personalfinance`, by feature, with `controller`, `service`, `repository`, `model` and `dto` inside (ADR 0006). Backend integration tests end in `IT` and sit at the root of the feature.
- "`BigDecimal` no Java e `NUMERIC(12,2)` no banco, nunca `double`." In JSON, amounts are strings with two decimals (`"0.00"`, never `"0"`).
- "Com seletor de mês e somas feitas no banco." No sum in Java or in the frontend: the frontend shows the strings the API sends.
- "Mês da despesa: é o do vencimento da fatura." "Sem duplicidade: pagar a fatura a marca como paga, sem criar outra despesa." Reports add transactions and installments, never invoice payments (ADR 0003).
- Every query filters by the session's user id (ADR 0004). Another user's data never enters a sum.
- "Today" is `LocalDate.now(clock)`, never `LocalDate.now()`.
- No new migration: the stage only reads.
- After changing controllers or DTOs: `./mvnw verify -Dit.test=OpenApiContractIT -Dopenapi.update=true` in `backend/`, then `npm run api:types` in `frontend/`.
- No secrets, real data or personal email; tests use `@example.com`.
- Write each test first and watch it fail.

## Decisions

- **What counts in a month:** transactions whose `due_on` is in the month, except `SKIPPED`, and installments of invoices whose `due_month` is the month. A transaction settled in another month still counts in its due month.
- **Planned and done:** planned (`expected`) is everything that counts; done (`realized`) is settled transactions plus installments of paid invoices. `result` is income minus expense, for each of the two.
- **Overdue:** pending transactions due before today, of any month, and unpaid invoices due before today. **Due soon:** pending transactions and unpaid invoices due from today to today + 7 days, inclusive. Both lists are by `dueOn`, then description, then id, and do not depend on the chosen month. Income and expenses both appear, marked by type.
- **Committed in future invoices:** the installments of unpaid invoices due after the current month (`due_month` after the first day of today's month). It does not depend on the chosen month: the current month's invoice is already in the month's expense.
- **Evolution:** the chosen month and the 11 before it, oldest first, always 12 entries, with planned income, planned expense and result. A month without data comes with zeros.
- **By category:** planned expenses of the month, transactions and installments together, by the purchase's or transaction's category, archived categories included. Ordered by amount, highest first, then name, then id. Categories with nothing do not appear.
- **Charts convert amounts to `number` only to draw.** ADR 0005 says the frontend never converts amounts; the bar lengths need numbers, so this stage records the exception in ADR 0008. Every text, tooltip and table cell still formats the API's string with `formatAmount`.
- **Chart form** (dataviz): the three indicators are stat tiles, not a chart. The evolution is a column chart with two series, `Entradas` in `#257de0` and `Saídas` in `#f47230`, one y axis, a legend, a tooltip and a table with the same data (orange is below 3:1 on white, so the table is required). The categories are ranked horizontal bars in one hue (`#257de0`), with each category's own color as a swatch beside its name. The app has no dark mode, so the charts have none either.
- **The month picker** moves from `features/transactions` to `components/MonthPicker.tsx` and takes the path of each month as a prop, so `/` and `/lancamentos` share it.

## Out of Scope

- Bank balance, budgets and goals (after v1).
- Choosing the window of "due soon" or the length of the evolution.
- Filtering the dashboard by card or category.

## Review Focus

1. A purchase of R$ 600 in 3x on 17/12, card closing 25 and due 5, adds R$ 200 to January, February and March, and paying January's invoice moves R$ 200 from planned-only to done without adding anything (Task 1).
2. A skipped occurrence of a fixed entry counts nowhere: not in the month, not in the evolution, not in categories, not as overdue (Tasks 1 and 2).
3. The evolution of January 2027 starts in February 2026 and crosses the year in order; a month before any data comes as `"0.00"` (Task 2).
4. At 22:00 in Brazil on 31/12, "today" is still 31/12: a transaction due that day is due soon, not overdue, and the current month for committed invoices is December (Task 1).
5. A second user's transactions and purchases, in the same month and category names, change none of the first user's numbers (Tasks 1 and 2).

## API Contract

All take the session; without it, 401. `month` is `yyyy-MM`; outside 2000-01 to 2100-12 or malformed, 400 with no body requirement beyond the existing handler.

| Request | Response |
|---|---|
| `GET /api/dashboard/summary?month=2027-01` | `{month, income: {expected, realized}, expense: {expected, realized}, result: {expected, realized}}` |
| `GET /api/dashboard/agenda` | `{overdue: [AgendaItem], upcoming: [AgendaItem], committed}` |
| `GET /api/dashboard/evolution?month=2027-01` | `[{month, income, expense, result}]`, 12 entries |
| `GET /api/dashboard/categories?month=2027-01` | `[{categoryId, name, color, amount}]` |

`AgendaItem` is `{kind, id, description, dueOn, amount, type}`: `kind` is `TRANSACTION` or `INVOICE`; for an invoice, `description` is the card name, `amount` its total and `type` is `EXPENSE`.

## File Structure

```
backend/src/main/java/com/personalfinance/dashboard/
  controller/DashboardController.java
  service/DashboardService.java          today from the clock, month bounds
  repository/DashboardRepository.java    the SQL, with JdbcClient
  dto/Totals.java, SummaryResponse.java, AgendaItem.java, AgendaKind.java,
      AgendaResponse.java, EvolutionMonth.java, CategoryExpense.java
backend/src/test/java/com/personalfinance/dashboard/
  DashboardTestSupport.java, SummaryIT.java, AgendaIT.java, EvolutionIT.java, CategoryExpenseIT.java
docs/adr/0008-dashboard-sums-in-the-database.md
frontend/src/api/dashboard.ts
frontend/src/components/MonthPicker.tsx                (moved)
frontend/src/features/home/HomePage.tsx                (becomes the dashboard)
frontend/src/features/home/useDashboard.ts
frontend/src/features/home/MonthSummary.tsx, Agenda.tsx, EvolutionChart.tsx, CategoryExpenses.tsx
frontend/src/features/home/HomePage.test.tsx, EvolutionChart.test.tsx, CategoryExpenses.test.tsx
```

---

### Task 1: Month summary and agenda (backend)

**Files:** create `dashboard/` (controller, service, repository, the DTOs of the summary and the agenda), `DashboardTestSupport`, `SummaryIT`, `AgendaIT`, ADR 0008; modify `backend/openapi.json`, `frontend/src/api/schema.d.ts`.

**Interfaces:**
- Consumes: the tables `transactions`, `installments`, `invoices`, `credit_cards`; test helpers `ApiClient.loggedIn`, `TransactionTestSupport.create/categoryId`, `MutableClock`, and the card helpers (copy `card`, `buy` and `payment` into `DashboardTestSupport`, since `CardTestSupport` is package-private).
- Produces:
  - `record Totals(@JsonFormat(STRING) BigDecimal expected, @JsonFormat(STRING) BigDecimal realized)`
  - `record SummaryResponse(YearMonth month, Totals income, Totals expense, Totals result)`
  - `enum AgendaKind { TRANSACTION, INVOICE }`
  - `record AgendaItem(AgendaKind kind, UUID id, String description, LocalDate dueOn, @JsonFormat(STRING) BigDecimal amount, CategoryType type)`
  - `record AgendaResponse(List<AgendaItem> overdue, List<AgendaItem> upcoming, @JsonFormat(STRING) BigDecimal committed)`
  - `DashboardService.summary(UUID userId, YearMonth month)`, `DashboardService.agenda(UUID userId)`
  - `DashboardService.UPCOMING_DAYS = 7`

- [ ] **Step 1: Write the failing tests** in `SummaryIT` (clock at 2026-12-21 12:00 in Brazil unless stated):
  - `monthAddsIncomeExpenseAndResultPlannedAndDone`: salary 5000.00 settled and rent 1500.00 pending in December → income `{5000.00, 5000.00}`, expense `{1500.00, 0.00}`, result `{3500.00, 5000.00}`.
  - `skippedOccurrenceCountsNowhere`: a fixed rule of 100.00, skip December's occurrence → December's expense `{0.00, 0.00}`.
  - `cardInstallmentsCountInTheInvoiceDueMonthOnce`: card closing 25, due 5; buy 600.00 in 3x on 2026-12-17 → January, February and March expense `{200.00, 0.00}`, December `{0.00, 0.00}`; move the clock to 2026-12-26, pay January's invoice (closed on 2026-12-25) on 2026-12-26 → January `{200.00, 200.00}`, and the count of `transactions` for the user is unchanged.
  - `settledInAnotherMonthCountsInItsDueMonth`: due 2026-11-30, settled 2026-12-01 → November realized includes it, December does not.
  - `anotherUsersDataIsNotCounted`: a second client with its own transactions and purchases in December → the first user's December is all `0.00`.
  - `invalidMonthAnswers400`: `2026-13`, `1999-12`, `2101-01`, empty → 400; no session → 401.
- [ ] **Step 2: Write the failing tests** in `AgendaIT`:
  - `overdueAndUpcomingFollowToday`: pending due 2026-12-20 (overdue), 2026-12-21 and 2026-12-28 (upcoming), 2026-12-29 (in neither), a settled one due 2026-12-20 (in neither), a skipped occurrence (in neither); lists ordered by `dueOn`, description, id.
  - `unpaidInvoicesAreOverdueOrUpcomingAndPaidOnesAreNot`: an invoice due 2027-01-05 is upcoming on 2026-12-29 with `kind` `INVOICE`, the card name as description and its total; overdue on 2027-01-06; in neither after it is paid.
  - `committedSumsUnpaidInvoicesDueAfterTheCurrentMonth`: 600.00 in 3x on 2026-12-17 → `committed` `600.00` on 2026-12-21; on 2027-01-26 with January paid → `400.00`.
  - `todayIsTheBrazilianDate`: clock at 2026-12-31 22:00 in Brazil (already 2027 in UTC) → a pending transaction due 2026-12-31 is upcoming, not overdue, and an unpaid invoice due 2027-01-05 still counts as committed.
  - `anotherUsersItemsDoNotAppear`.
- [ ] **Step 3: Run them and watch them fail:** `./mvnw verify -Dit.test='SummaryIT,AgendaIT'` → 404 on the new paths.
- [ ] **Step 4: Implement.** `DashboardRepository` takes `JdbcClient` and runs native SQL with `:userId` in every `WHERE`; sums use `coalesce(sum(...) FILTER (WHERE ...), 0)`, so empty months answer `0.00` (set scale 2 when mapping). Transactions exclude `status = 'SKIPPED'`; installments join `invoices` on `id` and `user_id`. `DashboardService` reads today from the `Clock`, passes month bounds as `LocalDate`, and computes nothing else. The controller rejects an unsupported month as `TransactionController.listTransactions` does.
- [ ] **Step 5: Write ADR 0008** in Portuguese, "Somas do dashboard feitas no banco": the `dashboard` feature only reads, and reads the tables of `transaction` and `card` in SQL instead of calling their services, so every sum is one query; charts convert amounts to `number` only to draw, an exception to ADR 0005; consequences: a change to those tables must update `DashboardRepository`, and the ITs are what catch it.
- [ ] **Step 6: Run the tests, regenerate the contract and types, run `./mvnw verify`.** All pass, no drift.
- [ ] **Step 7: Commit** `feat(backend): add month summary and agenda`.

### Task 2: Evolution and expenses by category (backend)

**Files:** modify `DashboardController`, `DashboardService`, `DashboardRepository`; create `dto/EvolutionMonth.java`, `dto/CategoryExpense.java`, `EvolutionIT`, `CategoryExpenseIT`; regenerate the contract and types.

**Interfaces:**
- Consumes: Task 1's repository, controller and `DashboardTestSupport`.
- Produces:
  - `record EvolutionMonth(YearMonth month, @JsonFormat(STRING) BigDecimal income, @JsonFormat(STRING) BigDecimal expense, @JsonFormat(STRING) BigDecimal result)`
  - `record CategoryExpense(UUID categoryId, String name, String color, @JsonFormat(STRING) BigDecimal amount)`
  - `DashboardService.evolution(UUID userId, YearMonth month)`, `DashboardService.categories(UUID userId, YearMonth month)`
  - `DashboardService.EVOLUTION_MONTHS = 12`

- [ ] **Step 1: Write the failing tests** in `EvolutionIT`:
  - `twelveMonthsEndingAtTheChosenOneOldestFirst`: `month=2027-01` → months `2026-02` … `2027-01`, 12 entries, all `"0.00"` for a new user.
  - `monthsAddTransactionsAndInstallments`: salary 5000.00 in December, rent 1500.00 in December, 600.00 in 3x on 2026-12-17 → December `{5000.00, 1500.00, 3500.00}`, January `{0.00, 200.00, -200.00}`.
  - `skippedAndOtherUsersDataAreLeftOut`.
  - `februaryAndLeapYear`: a transaction due 2028-02-29 lands in `2028-02`.
- [ ] **Step 2: Write the failing tests** in `CategoryExpenseIT`:
  - `transactionsAndInstallmentsOfACategoryAddUp`: `Alimentação` with a 50.00 transaction in January and a 600.00 in 3x purchase in that category → January `Alimentação` `250.00`, with the category's name and color.
  - `orderedByAmountThenName`: two categories with the same amount come by name.
  - `incomeSkippedAndEmptyCategoriesAreLeftOut`.
  - `archivedCategoryStillAppears`.
  - `anotherUsersDataIsNotCounted`; `invalidMonthAnswers400`.
- [ ] **Step 3: Watch them fail.**
- [ ] **Step 4: Implement.** Evolution uses `generate_series` over the 12 first days of month, left-joined to the transaction sums by `date_trunc('month', due_on)` and to the installment sums by `due_month`, so every month comes. Categories `UNION ALL` the month's expense transactions and installments (category from `card_purchases`) before grouping and joining `categories`.
- [ ] **Step 5: Run the tests, regenerate the contract and types, run `./mvnw verify`.**
- [ ] **Step 6: Commit** `feat(backend): add 12-month evolution and expenses by category`.

### Task 3: Dashboard page with indicators and agenda (frontend)

**Files:** move `features/transactions/MonthPicker.tsx` to `components/MonthPicker.tsx`; create `api/dashboard.ts`, `features/home/useDashboard.ts`, `MonthSummary.tsx`, `Agenda.tsx`, `HomePage.test.tsx`; modify `HomePage.tsx`, `TransactionsPage.tsx`.

**Interfaces:**
- Consumes: Task 1's endpoints and generated types; `formatAmount`, `formatDate`, `formatMonth`, `currentMonth`, `isMonth`; `RefreshError`.
- Produces:
  - `MonthPicker({ month, pathFor, titleRef })`, with `pathFor: (month: string) => string`; `/lancamentos` passes `monthPath`, `/` passes ``(month) => `/?mes=${month}` ``.
  - `api/dashboard.ts`: types `Summary`, `Agenda`, `AgendaItem`, `EvolutionMonth`, `CategoryExpense` from `schema.d.ts`; `fetchSummary(month)`, `fetchAgenda()`, `fetchEvolution(month)`, `fetchCategoryExpenses(month)`.
  - `useDashboard.ts`: `useSummary(month)`, `useAgenda()`, `useEvolution(month)`, `useCategoryExpenses(month)`, keys `['dashboard', 'summary', month]` and so on, `retry: false` like the other screen queries.

- [ ] **Step 1: Write the failing tests** in `HomePage.test.tsx` (`renderLoggedIn('/')`, routes for the four endpoints; Task 4's two endpoints answer `[]` here):
  - shows `Olá, Ana`, the month picker for the current month, and its links go to `/?mes=` of the previous and next months;
  - `?mes=2027-01` asks `GET /api/dashboard/summary?month=2027-01`, and an invalid `?mes=` falls back to the current month;
  - three tiles, `Entradas`, `Saídas` and `Resultado`, each with `Realizado` and `Previsto` formatted from the strings (`R$ 5.000,00`); a negative result shows `-R$ 200,00`;
  - `Atrasados` and `Próximos 7 dias` list each item with description, date (`dd/mm/aaaa`), amount and `Entrada`/`Saída`; a transaction links to `/lancamentos/{id}`, an invoice to `/faturas/{id}`; empty lists say `Nada atrasado.` and `Nada vence nos próximos 7 dias.`;
  - `Comprometido em faturas futuras` shows `committed`;
  - a failed summary shows `Não foi possível carregar o resumo do mês.` with `Tentar novamente`, while the agenda still shows; a failed agenda does the same with `Não foi possível carregar os vencimentos.`;
  - the `/lancamentos` tests still pass with the moved picker.
- [ ] **Step 2: Watch them fail.**
- [ ] **Step 3: Implement.** Tiles in a grid that is one column at 360 px and three from `sm`. The month title is the `h2` of the picker; sections use `h2`/`h3` under it. Each part handles its own loading and error, as `MonthInvoices` does.
- [ ] **Step 4: Run `npm test`, `npm run lint`, `npm run build`.**
- [ ] **Step 5: Commit** `feat(frontend): show month summary and agenda on the home page`.

### Task 4: Evolution chart and expenses by category (frontend)

**Files:** `npm install recharts@^3.11.3 react-is` in `frontend/`; add `formatShortMonth(month: string): string` to `lib/dates.ts`; create `EvolutionChart.tsx`, `CategoryExpenses.tsx` and their tests; modify `HomePage.tsx`, `test/setup.ts` if Recharts needs `ResizeObserver` in jsdom.

**Interfaces:**
- Consumes: Task 3's hooks and API types.
- Produces: `EvolutionChart({ months: EvolutionMonth[] })`, `CategoryExpenses({ categories: CategoryExpense[] })`, both rendered by `HomePage` under `Últimos 12 meses` and `Despesas por categoria`.

- [ ] **Step 1: Write the failing tests:**
  - `EvolutionChart.test.tsx`: a table with caption `Últimos 12 meses`, header `Mês`, `Entradas`, `Saídas`, `Resultado`, one row per month with the month as `formatShortMonth` gives it (`jan/2027`) and the amounts formatted from the strings; the legend names `Entradas` and `Saídas`; the chart's SVG wrapper is `aria-hidden`.
  - `lib/dates.test.ts`: `formatShortMonth('2027-01')` is `'jan/2027'` and `formatShortMonth('2026-12')` is `'dez/2026'` (also used for the chart's x axis).
  - `CategoryExpenses.test.tsx`: one item per category, in the API's order, with the name, the formatted amount and a swatch of its color; the first bar is 100% wide and one of half the amount is 50%; an empty list says `Nenhuma despesa neste mês.`.
  - `HomePage.test.tsx`: both sections load from `?mes=`, and each one's failure shows its own message and `Tentar novamente` without hiding the rest.
- [ ] **Step 2: Watch them fail.**
- [ ] **Step 3: Implement.** Read the installed Recharts types for the API (Recharts 3): a `BarChart` 240 px high that fills the width, `Bar`s with 4 px rounded tops and a 2 px gap, recessive grid, a y axis with compact labels, a `Tooltip` whose content formats the entry's original string, and a `Legend`. `Number(amount)` appears only in the data given to Recharts and in the category bar widths; leave a one-line comment there pointing to ADR 0008. The table may sit under a `<details>` labelled `Ver tabela`, open in tests through the role query; it must be in the DOM.
- [ ] **Step 4: Run `npm test`, `npm run lint`, `npm run build`.** The build has no new warning beyond the bundle size, if any.
- [ ] **Step 5: Commit** `feat(frontend): add evolution chart and expenses by category`.

### Task 5: Verification and delivery

- [ ] **Step 1:** README: status line and checklist mark the dashboard done; describe the home page in the usage section.
- [ ] **Step 2:** Full checks: `./mvnw verify` in `backend/`; `npm test`, `npm run lint`, `npm run build` in `frontend/`; no contract drift.
- [ ] **Step 3:** Browser check at 360 px and at 1280 px on a throwaway database (never the user's container on 5432): register, record salary and rent, buy 600.00 in 3x, open `/` in December and January, check the tiles, the agenda, the committed amount, the chart with its tooltip and table, the category bars; pay the January invoice and see realized change; no 5xx and no page error. Look at the screenshots for overlapping labels.
- [ ] **Step 4:** Commit `docs: document dashboard stage`; push and open the PR closing #15 and #16 only with the owner's approval.
