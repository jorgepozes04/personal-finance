# Stage 4: Credit Cards Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A person registers their cards, records a purchase in installments once, sees each installment in the invoice of the month it is due, and pays the invoice without counting the expense twice.

**Architecture:** A new backend feature, `card`, owns cards, purchases, installments and invoices. Installments are not transactions: each one belongs to an invoice, and the invoice's due month is the month of the expense (ADR 0003). A pure class computes the installments and their invoices, so the financial rules are unit tested apart from the database. An invoice is created when its first installment arrives and removed when its last one leaves; a lock on the invoice rows serializes payments and purchases.

**Tech Stack:** Spring Boot 4.2.0, PostgreSQL 18, Flyway; React, TanStack Query, Vitest. No new dependency.

**Spec:** `docs/superpowers/specs/2026-12-17-personal-finance-design.md`, financial rules 1 to 6 and 9 (also ADRs 0003, 0004 and 0006)

**Issues:** #12 (Tasks 1 and 4), #13 (Tasks 2 and 5), #14 (Tasks 3 and 6).

## Global Constraints

- Code, tables and commits in English (Conventional Commits); UI, API messages and docs in Portuguese.
- Base package `com.personalfinance`, by feature, with `controller`, `service`, `repository`, `model` and `dto` inside. Shared code in `shared`. Backend integration tests end in `IT` and sit at the root of the feature.
- "`BigDecimal` no Java e `NUMERIC(12,2)` no banco, nunca `double`." In JSON, amounts are strings, and the frontend never converts them to `number`.
- "Parcelas: a soma é sempre igual ao total, e os centavos restantes vão para a primeira. R$ 100 em 3x = 33,34 + 33,33 + 33,33."
- "Fatura da compra: compra antes do dia de fechamento entra na fatura atual; no dia do fechamento ou depois, na seguinte."
- "Mês da despesa: é o do vencimento da fatura. Com fechamento dia 25 e vencimento dia 5, uma compra em 17/12 conta em janeiro."
- "Sem duplicidade: pagar a fatura a marca como paga, sem criar outra despesa."
- "Meses curtos: dia 31 vira o último dia do mês."
- "Fatura paga: suas compras não podem ser editadas nem excluídas até o pagamento ser desfeito."
- Never edit migrations V1 to V4.
- Every query takes the user id from the session; another user's resource answers 404. Foreign keys carry `user_id` (ADR 0004).
- "Today" is `LocalDate.now(clock)`, never `LocalDate.now()`.
- Amounts are typed with `AmountField` and dates with `DateField` (dd/mm/aaaa).
- No secrets, real data or personal email; tests use `@example.com`.
- Write each test first and watch it fail.

## Decisions

- **Closing date of a month:** the card's closing day in that month, or its last day when shorter. A purchase before that date goes to the invoice that closes in its month; on that date or later, to the one that closes the next month.
- **Due date:** in the month of the closing when the due day is after the closing day; otherwise in the following month. The invoice is identified by its due month, the month of the expense.
- **Installment `n`** (1-based) goes to the invoice `n - 1` months after the first one.
- **From 1 to 24 installments**, each at least R$ 0,01.
- **A purchase is an expense** with an expense category, dated today or earlier.
- **Changing the closing or due day** applies to invoices that do not exist yet. Existing invoices keep their dates.
- **An invoice can be paid only from its closing date**, with a payment date not in the future. Before that it still receives purchases.
- **A purchase is locked** while any of its invoices is paid: no edit, no delete. A new or edited purchase that would land in a paid invoice is refused.
- **Editing a purchase replaces its installments.** Invoices left empty are removed.
- **Available limit** is the limit minus the installments in unpaid invoices. It may be negative: the purchase happened, so it is recorded.
- **A card with purchases cannot be deleted, only archived.** An archived card receives no new purchases, but its invoices can still be viewed and paid.
- **The month list** (`/lancamentos`) shows the invoices due that month, linked to them, apart from the transactions. Paying is done on the invoice.

## Out of Scope

- Partial payment, refunds and automatic subscriptions (after v1).
- Totals, overdue indicators and charts (stage 5).
- Moving an installment to another invoice by hand.

## Review Focus

1. A purchase on the closing day, and one on day 31 with closing day 31 in January, go to the next invoice (Task 2).
2. A purchase on 17 December, in 12 installments, ends in the invoice due in December 2027 (Task 2).
3. A payment that commits while a purchase waits for the same invoice makes the purchase fail, never land in a paid invoice (Task 3).
4. At 22:00 in Brazil, "today" is still the Brazilian date for future dates and invoice status (Tasks 2 and 3).
5. Editing a purchase from 3 to 2 installments removes the third invoice when it is left empty, and keeps it when it has other purchases (Task 2).

## API Contract

| Request | Success | Failure |
|---|---|---|
| `GET /api/cards` | 200 list ordered by `archived`, `name`, id | |
| `GET /api/cards/{id}` | 200 | 404 |
| `POST /api/cards` `{name, limit, closingDay, dueDay}` | 201 | 400 |
| `PUT /api/cards/{id}` `{name, limit, closingDay, dueDay, archived}` | 200 | 400, 404 |
| `DELETE /api/cards/{id}` | 204 | 404, 409 |
| `GET /api/cards/{id}/invoices` | 200 list ordered by `dueMonth` | 404 |
| `GET /api/invoices?month=2027-01` | 200 invoices due that month, of all cards, ordered by card name | 400 |
| `GET /api/invoices/{id}` | 200, with its installments | 404 |
| `PUT /api/invoices/{id}/payment` `{paidOn}` | 200, also when already paid (new date) | 400, 404, 409 |
| `DELETE /api/invoices/{id}/payment` | 200; changes nothing unless paid | 404 |
| `POST /api/purchases` `{cardId, description, amount, installmentCount, purchasedOn, categoryId}` | 201 | 400, 409 |
| `GET /api/purchases/{id}` | 200 | 404 |
| `PUT /api/purchases/{id}`, same body | 200 | 400, 404, 409 |
| `DELETE /api/purchases/{id}` | 204 | 404, 409 |

- `CardResponse {id, name, limit, availableLimit, closingDay, dueDay, archived}`.
- `InvoiceResponse {id, cardId, cardName, dueMonth ("2027-01"), closingOn, dueOn, paidOn, total, status}`, `paidOn` nullable, `status` one of `OPEN` (before closing), `CLOSED`, `OVERDUE` (closed, unpaid, after the due date) and `PAID`.
- `InvoiceDetailResponse` = `InvoiceResponse` plus `installments: [{purchaseId, description, purchasedOn, number, count, amount, category}]`, ordered by `purchasedOn`, description, number.
- `PurchaseResponse {id, cardId, description, amount, installmentCount, purchasedOn, category, locked, installments: [{number, amount, invoiceId, dueMonth}]}`.

`description`, `amount`, `categoryId` and control characters follow the rules and messages of stage 2. New cases:

| Field or case | Rule | Message |
|---|---|---|
| `name` | required, up to 60, unique per user ignoring case | `Informe um nome.` / `O nome deve ter no máximo 60 caracteres.` / `Já existe um cartão com este nome.` |
| `limit` | as an amount | `FieldMessages.AMOUNT` |
| `closingDay`, `dueDay` | required, 1 to 31 | `Informe um dia de 1 a 31.` |
| `archived` | required on update | `Informe se o cartão está arquivado.` |
| `installmentCount` | required, 1 to 24 | `Informe de 1 a 24 parcelas.` |
| amount below 0,01 per installment | 400 on `installmentCount` | `Cada parcela precisa ter pelo menos R$ 0,01.` |
| `purchasedOn`, `paidOn` | required, supported range, not in the future | `Informe uma data válida.` / `A data não pode estar no futuro.` |
| income category | 400 on `categoryId` | `Escolha uma categoria de saída.` |
| archived or other user's card | 400 on `cardId` | `Este cartão está arquivado.` / `Escolha um cartão.` |
| missing card, invoice, purchase | 404 | `Cartão não encontrado.` / `Fatura não encontrada.` / `Compra não encontrada.` |
| deleting a card with purchases | 409 | `Este cartão tem compras. Arquive-o em vez de excluir.` |
| landing in a paid invoice | 409 | `A compra cairia numa fatura já paga. Desfaça o pagamento dela antes.` |
| editing or deleting a locked purchase | 409 | `Esta compra está numa fatura paga. Desfaça o pagamento antes de alterá-la.` |
| paying before the closing date | 409 | `A fatura ainda não fechou.` |

---

### Task 1: Cards

**Files:**
- Move to `shared/validation/FieldMessages`: `DAY` from `RecurringRuleMessages` and `FUTURE` from `TransactionMessages`
- Create: `backend/src/main/resources/db/migration/V5__create_credit_cards.sql`
- Create in `card/`: `controller/CardController`, `service/CardService`, `repository/CardRepository`, `model/CreditCard`, `dto/CardRequest`, `dto/UpdateCardRequest`, `dto/CardResponse`, `validation/CardMessages`
- Test: `card/CardIT`

**Interfaces (produces):**
- `CardService.requireUsable(UUID userId, UUID cardId, CreditCard current): CreditCard`: 400 on `cardId` when missing or another user's (`Escolha um cartão.`) or archived, unless it is `current`. Same shape as `CategoryService.requireUsable`.
- `CreditCard.closingOn(YearMonth month): LocalDate` and `CreditCard.dueOnAfterClosing(LocalDate closingOn): LocalDate`, both clamping short months.

`credit_cards`: `id`, `user_id`, `name varchar(60)`, `limit_amount numeric(12,2) CHECK (> 0)`, `closing_day` and `due_day` integer 1 to 31, `archived boolean NOT NULL DEFAULT false`, `created_at`, `UNIQUE (id, user_id)`, unique index on `(user_id, lower(name))`.

In this task `availableLimit` equals `limit`; Task 3 computes it.

- [ ] Move the two messages without changing behavior. Run `./mvnw verify`; expect success and an unchanged `openapi.json`. Commit: `refactor(backend): share day and future date messages`.
- [ ] Write `CardIT`:
  - create, read, list in the contract's order, update and archive, with each row of the message table for card fields answering 400 on its field;
  - `Nubank` and `nubank` cannot coexist for one user, but can for two users;
  - deleting a card without purchases answers 204, then 404;
  - with two users, Bia neither lists, reads, updates nor deletes Ana's card (404); without a session, 401.
- [ ] Unit test `CreditCard`: closing day 31 gives `2027-02-28` and `2027-03-31`; closing 25 and due 5 give due `2027-01-05` for closing `2026-12-25`; closing 3 and due 10 give `2027-01-10` for `2027-01-03`; equal days give the next month.
- [ ] Run them; expect failures. Implement. Expect success.
- [ ] Regenerate the contract and types. Run `./mvnw verify` and `npm run build`; expect success.
- [ ] Commit: `feat(backend): add credit cards`.

### Task 2: Purchases in installments

**Files:**
- Create: `backend/src/main/resources/db/migration/V6__create_card_purchases.sql`
- Create in `card/`: `model/InstallmentPlan`, `model/CardPurchase`, `model/Installment`, `model/Invoice`, `repository/PurchaseRepository`, `repository/InvoiceRepository`, `service/PurchaseService`, `controller/PurchaseController`, `dto/PurchaseRequest`, `dto/PurchaseResponse`
- Modify: `card/service/CardService` (delete answers 409 with purchases)
- Test: `card/model/InstallmentPlanTest`, `card/PurchaseIT`

**Interfaces (produces):**
- `InstallmentPlan.of(BigDecimal amount, int count, LocalDate purchasedOn, int closingDay, int dueDay): List<PlannedInstallment>`, with `record PlannedInstallment(int number, BigDecimal amount, YearMonth dueMonth, LocalDate closingOn, LocalDate dueOn)`.
- `InvoiceRepository.lockForPurchase(UUID userId, UUID cardId, List<PlannedInstallment> plan): Map<YearMonth, Invoice>`: inserts the missing invoices with `ON CONFLICT DO NOTHING`, then locks all of them ordered by due month.
- `PurchaseService.create`, `get`, `update`, `delete`, each with the user id first.

Tables:
- `invoices`: `id`, `user_id`, `card_id`, `due_month date` (first day, checked), `closing_on`, `due_on`, `paid_on` nullable, `UNIQUE (card_id, due_month)`, `UNIQUE (id, user_id)`, `FOREIGN KEY (card_id, user_id) REFERENCES credit_cards (id, user_id)`.
- `card_purchases`: `id`, `user_id`, `card_id`, `category_id`, `type varchar(7) NOT NULL DEFAULT 'EXPENSE' CHECK (type = 'EXPENSE')`, `description varchar(120)`, `amount numeric(12,2) CHECK (> 0)`, `installment_count` 1 to 24, `purchased_on`, `created_at`, `UNIQUE (id, user_id)`, and foreign keys to the card and to `categories (id, user_id, type)`.
- `installments`: `id`, `user_id`, `purchase_id ... ON DELETE CASCADE`, `invoice_id`, `number`, `amount numeric(12,2) CHECK (> 0)`, `UNIQUE (purchase_id, number)`, foreign keys with `user_id`, index on `invoice_id`.

- [ ] Write `InstallmentPlanTest`:
  - R$ 100,00 in 3: `33.34`, `33.33`, `33.33`; R$ 0,05 in 3: `0.03`, `0.01`, `0.01`; R$ 1.000,00 in 7 and R$ 600,00 in 3 (`200.00` each) sum to the total;
  - closing 25, due 5: purchase `2026-12-17` is due `2027-01-05`; `2026-12-25` is due `2027-02-05`;
  - closing 31: purchase `2027-01-30` closes `2027-01-31`; `2027-01-31` closes `2027-02-28`;
  - closing 3, due 10: purchase `2026-12-17` closes `2027-01-03` and is due `2027-01-10`;
  - `2026-12-17` in 12 installments, closing 25 and due 5: due months `2027-01` to `2027-12`;
  - due day 31 and February: due `2027-02-28`.
- [ ] Write `PurchaseIT`, with the clock at `2026-12-21T12:00`:
  - R$ 600,00 in 3 on closing 25 and due 5 creates three invoices, January to March 2027, with R$ 200,00 each, and no transaction;
  - two purchases in the same month share an invoice;
  - each row of the message table for purchase fields answers 400 on its field and creates nothing; `purchasedOn` of `2026-12-22` is in the future at `2026-12-21T22:00`;
  - an archived card is refused, but an existing purchase on it can still be edited;
  - editing from 3 to 2 installments removes the third invoice when empty, and keeps it when another purchase uses it; changing the card moves the installments;
  - deleting removes the installments and the empty invoices; a card with purchases answers 409 on delete;
  - with two users, Bia gets 404 on Ana's purchase, and 400 when using Ana's card or category;
  - a direct SQL insert of an installment pointing to another user's invoice, or of a purchase with an income category, is rejected by the database.
- [ ] Run them; expect failures. Implement. Expect success.
- [ ] Regenerate the contract and types. Run `./mvnw verify` and `npm run build`; expect success.
- [ ] Commit: `feat(backend): record card purchases in installments`.

### Task 3: Invoices and payment

**Files:**
- Create in `card/`: `controller/InvoiceController`, `service/InvoiceService`, `dto/InvoiceResponse`, `dto/InvoiceDetailResponse`, `dto/PaymentRequest`
- Modify: `card/service/PurchaseService` (409 for paid invoices), `card/repository/CardRepository` (`availableLimit`)
- Test: `card/InvoiceIT`, `card/InvoiceConcurrencyIT`

**Interfaces:**
- Consumes: `InvoiceRepository.lockForPurchase`, `PurchaseRepository`, `RowLock` and `awaitWaiters`.
- Produces: the invoice endpoints; `InvoiceStatus`; `PurchaseResponse.locked`; `CardResponse.availableLimit` summed in the database.

- [ ] Write `InvoiceIT`, with the purchases of Task 2:
  - the card lists its invoices by due month with totals; `GET /api/invoices?month=2027-01` lists that month's invoices of every card; an invalid month answers 400;
  - the detail lists installments as `1/3`, `2/3`, with description, date and category;
  - status is `OPEN` before `2026-12-25`, `CLOSED` from that day, `OVERDUE` after `2027-01-05`, and `PAID` once paid;
  - paying before the closing date answers 409; a future `paidOn` answers 400; paying creates no transaction and leaves the installments unchanged; paying again changes the date; undoing returns to the previous status;
  - a purchase with an installment in a paid invoice is `locked`, and editing or deleting it answers 409; after undoing the payment both work;
  - a new purchase that would land in a paid invoice answers 409 and creates nothing;
  - `availableLimit` is the limit minus the installments of unpaid invoices, and goes back up when one is paid;
  - with two users, Bia gets 404 on Ana's invoices and payments, and Ana's month list does not include Bia's invoices.
- [ ] Write `InvoiceConcurrencyIT`:
  - a purchase that waits for the invoice row while a payment commits answers 409 and adds no installment;
  - a payment that waits while a purchase commits pays the invoice with the new installment in it;
  - deleting a purchase while the invoice is paid concurrently answers 409 or succeeds before the payment, and never leaves a paid invoice without its installment.
- [ ] Run them; expect failures. Implement. Expect success.
- [ ] Regenerate the contract and types. Run `./mvnw verify` and `npm run build`; expect success.
- [ ] Commit: `feat(backend): pay card invoices`.

### Task 4: Card screens

**Files:**
- Create in `frontend/src/`: `api/cards.ts`, `features/cards/CardsPage.tsx`, `features/cards/CardFormPage.tsx`, `features/cards/useCards.ts`
- Modify: `App.tsx`, `layout/AppLayout.tsx`, `lib/dates.ts` if a helper is missing
- Test: `features/cards/CardsPage.test.tsx`, `features/cards/CardFormPage.test.tsx`

**Interfaces (produces):**
- `type Card = components['schemas']['CardResponse']`; keys `['cards']` and `['card', id]`, the latter with `gcTime: 0`.

| Route | Screen |
|---|---|
| `/cartoes` | list, linked as `Cartões` between `Fixos` and `Categorias` |
| `/cartoes/novo` | creation form |
| `/cartoes/:id/editar` | edit form with archive and delete |

- [ ] Write `CardsPage.test.tsx`:
  - each row shows the name, `Limite R$ 5.000,00`, `Disponível R$ 4.400,00`, `Fecha dia 25 · vence dia 5`, and links to `/cartoes/{id}`;
  - archived cards sit in a collapsed `Arquivados` section;
  - no cards shows `Nenhum cartão.`; loading, a failed load (`Não foi possível carregar os cartões.`) and a failed refresh behave as on the other lists.
- [ ] Write `CardFormPage.test.tsx`:
  - fields `Nome`, `Limite`, `Dia do fechamento`, `Dia do vencimento`; the hint of the closing day is `Compras a partir deste dia vão para a fatura seguinte.`;
  - creating sends the limit as a string and the days as numbers;
  - a day that is not a whole number from 1 to 31 shows `Informe um dia de 1 a 31.` and sends nothing;
  - editing shows `Mudar os dias vale para as próximas faturas.`, and archives with a checkbox `Arquivado`;
  - `Excluir` asks `Excluir este cartão?`; a 409 shows its detail beside the button;
  - API field errors appear on their fields, and the first is focused; an unknown id shows `Cartão não encontrado.` with a link back.
- [ ] Run `npm test`; expect failures. Implement, usable at 360 px wide and by keyboard. Expect success, then run lint and build.
- [ ] Commit: `feat(frontend): add card screens`.

### Task 5: Purchase form and card page

**Files:**
- Create in `frontend/src/`: `api/purchases.ts`, `api/invoices.ts`, `features/cards/CardPage.tsx`, `features/cards/PurchaseFormPage.tsx`, `features/cards/usePurchases.ts`, `features/cards/useInvoices.ts`
- Modify: `App.tsx`
- Test: `features/cards/CardPage.test.tsx`, `features/cards/PurchaseFormPage.test.tsx`

**Interfaces:**
- Consumes: `Card`, `AmountField`, `DateField`, `CategoryChoice`, `DeleteSection`.
- Produces: `type Invoice`, `type InvoiceDetail`, `type Purchase`; keys `['invoices', ...]`, `['invoice', id]`, `['purchase', id]`. Writing a purchase or a payment invalidates `['cards']`, `['card']`, `['invoices']`, `['invoice']` and `['purchase']`.

| Route | Screen |
|---|---|
| `/cartoes/:id` | card page: limits, invoices, `Nova compra`, `Editar cartão` |
| `/compras/nova?cartao={id}` | purchase form |
| `/compras/:id` | purchase edit with delete |

- [ ] Write `CardPage.test.tsx`:
  - the open and closed invoices come first, each with `Fatura de janeiro de 2027`, `Vence 05/01/2027`, the total and its status (`Aberta`, `Fechada`, `Vencida`), linking to `/faturas/{id}`; paid ones sit in a collapsed `Pagas` section;
  - no invoices shows `Nenhuma compra neste cartão.`; an unknown card shows `Cartão não encontrado.`.
- [ ] Write `PurchaseFormPage.test.tsx`:
  - fields `Cartão` (active cards, the one from the URL chosen), `Descrição`, `Valor total`, `Parcelas` (1 to 24, default 1), `Data da compra` (today), `Categoria` (expense only);
  - the hint under `Parcelas` follows the inputs: `3x de R$ 200,00` and `33,34 na primeira e 33,33 nas demais` when they differ;
  - the hint under `Data da compra` says `Primeira parcela na fatura de janeiro de 2027, que vence 05/01/2027.`, computed as in `InstallmentPlan`;
  - creating sends the amount as a string and returns to the card page;
  - a locked purchase shows `Esta compra está numa fatura paga. Desfaça o pagamento para alterá-la.`, with the fields disabled and no `Excluir`;
  - a 409 shows its detail; field errors and an unknown id behave as on the other forms.
- [ ] Run `npm test`; expect failures. Implement, usable at 360 px wide and by keyboard. Expect success, then run lint and build.
- [ ] Commit: `feat(frontend): record purchases and show card invoices`.

### Task 6: Invoice page and month list

**Files:**
- Create: `frontend/src/features/cards/InvoicePage.tsx`, `frontend/src/features/cards/InvoicePayment.tsx`, `frontend/src/features/transactions/MonthInvoices.tsx`
- Modify: `App.tsx`, `features/transactions/TransactionsPage.tsx`
- Test: `features/cards/InvoicePage.test.tsx`, `features/transactions/TransactionsPage.test.tsx`

| Route | Screen |
|---|---|
| `/faturas/:id` | invoice: card, due date, status, total, installments, payment |

- [ ] Write `InvoicePage.test.tsx`:
  - each installment shows description, `Parcela 2 de 3`, purchase date, category and amount, linking to `/compras/{purchaseId}`;
  - an open invoice says `A fatura fecha em 25/12/2026.` and offers no payment;
  - a closed one offers `Pagar fatura`, which asks the date (today, as in settling) and pays; a paid one shows `Paga em 05/01/2027` and `Desfazer pagamento`;
  - a 409 shows its detail; the button is disabled while its request runs and the focus returns to it.
- [ ] Add to `TransactionsPage.test.tsx`: the month shows a `Faturas` section with `Nubank`, the total, the due date and the status, linking to the invoice; a month without invoices has no such section; a failed load of the invoices says `Não foi possível carregar as faturas.` without hiding the transactions.
- [ ] Run `npm test`; expect failures. Implement. Expect success, then run lint and build.
- [ ] Commit: `feat(frontend): pay invoices and show them in the month`.

### Task 7: Verification and delivery

**Files:** Modify `README.md`.

- [ ] README: update the status, check stage 4 in the roadmap, add `card/` to the structure, and describe `/cartoes`, purchases and invoices.
- [ ] Start a temporary PostgreSQL container, the API and Vite on free ports, leaving the user's database and processes alone. In a browser: create a card with closing 25 and due 5, buy R$ 600,00 in 3x on 17/12, check R$ 200,00 in the invoices of January, February and March and in the month lists, pay January, confirm the purchase is locked and nothing was duplicated, undo the payment, edit to 2x, delete the purchase. Repeat the main path at 360 px and with the keyboard only.
- [ ] Run `./mvnw verify`, `npm run api:types` followed by `git diff --exit-code`, `npm run lint`, `npm test` and `npm run build`; expect success.
- [ ] Commit: `docs: document card stage`.
- [ ] With the repository owner's approval, push and open a pull request with `Closes #12`, `Closes #13` and `Closes #14`. Expect `backend` and `frontend` green. After the owner merges it, tag `v0.5.0` on the merge commit.
