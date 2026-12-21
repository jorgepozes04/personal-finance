# Stage 3: Recurring Rules Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A person registers a fixed income or expense once, sees it expected in the coming months, and can adjust or skip a single month without touching the rule.

**Architecture:** A new backend feature, `recurrence`, owns the rules. Occurrences are ordinary rows of `transactions` that point to their rule, so the month list, editing and settlement already work for them. `recurrence` depends on `transaction`, never the reverse. Rows are generated when a rule is saved, when the application starts and daily; a lock on the rule serializes this and a unique constraint is the backstop.

**Tech Stack:** Spring Boot 4.2.0 (`@Scheduled`), PostgreSQL 18, Flyway; React, TanStack Query, Vitest. No new dependency.

**Spec:** `docs/superpowers/specs/2026-12-17-personal-finance-design.md`, financial rules 1, 6, 7 and 8 (also ADRs 0004, 0005 and 0006)

**Issues:** #10 (Tasks 1, 3 and 4), #11 (Tasks 2 and 5).

## Global Constraints

- Code, tables and commits in English (Conventional Commits); UI, API messages and docs in Portuguese.
- Base package `com.personalfinance`, by feature, with `controller`, `service`, `repository`, `model` and `dto` inside. Shared code in `shared`. Backend integration tests end in `IT` and sit at the root of the feature.
- "`BigDecimal` no Java e `NUMERIC(12,2)` no banco, nunca `double`." In JSON, amounts are strings, and the frontend never converts them to `number`.
- "Meses curtos: dia 31 vira o último dia do mês."
- "Ocorrências nascem pendentes e o usuário confirma. São geradas para os próximos 12 meses ao criar a regra, ao iniciar a aplicação e diariamente. A restrição única `(rule_id, reference_month)` impede duplicatas."
- "Editar uma regra fixa: altera só ocorrências pendentes do mês atual em diante que não foram ajustadas manualmente."
- Never edit migrations V1 to V3.
- Every query takes the user id from the session; another user's resource answers 404. The only exception is the job of Task 1.
- "Today" is `LocalDate.now(clock)`, never `LocalDate.now()`.
- No secrets, real data or personal email; tests use `@example.com`.
- Write each test first and watch it fail.

## Decisions

- **Twelve months means the current one and the next eleven.** Past months are never generated, even if the rule started earlier.
- **Start and end are dates, both inclusive.** A month has an occurrence when its due date falls between them. A rent due on day 5, created on 21 December and starting that day, begins in January.
- **An occurrence cannot be deleted, only skipped.** The next daily run would create a deleted one again.
- **Editing an occurrence marks it as adjusted**, but only if a value changed. Moving its due date to another month keeps its reference month.
- **A new end or start removes** the pending, unadjusted occurrences from the current month on that fall outside the range. Settled, skipped and adjusted ones stay.
- **To stop a rule, set its end. To undo a mistake, delete it.** Deleting removes its pending and skipped occurrences from the current month on, adjusted ones included. The others stay as ordinary transactions.
- **A rule keeps working after its category is archived**, as transactions do.

## Out of Scope

- Frequencies other than monthly, automatic settlement, reminders, and undoing an adjustment.
- Month totals and overdue indicators (stage 5); subscriptions on a card (after v1).

## Review Focus

1. Day 31 gives 28 February and then 31 March again, not 28 March (Task 1).
2. At 22:00 on 31 December in Brazil, the current month is still December (Task 1).
3. Running the generation again, or at the same time as an edit, creates no duplicate (Tasks 1 and 3).
4. A payment recorded while the rule is being edited survives, and keeps the amount that was paid (Task 3).
5. A skipped month stays skipped after the daily run and after the rule is edited (Tasks 2 and 3).

## API Contract

| Request | Success | Failure |
|---|---|---|
| `GET /api/recurring-rules` | 200 list ordered by `dayOfMonth`, `description`, id; ended ones included | |
| `GET /api/recurring-rules/{id}` | 200 | 404 |
| `POST /api/recurring-rules` `{description, amount, dayOfMonth, categoryId, startsOn, endsOn?}` | 201 | 400 |
| `PUT /api/recurring-rules/{id}`, same body; without `endsOn` the rule has no end | 200 | 400, 404 |
| `DELETE /api/recurring-rules/{id}` | 204 | 404 |
| `PUT /api/transactions/{id}/skip`, no body | 200, also when already skipped | 404, 409 |
| `DELETE /api/transactions/{id}/skip` | 200; changes nothing unless skipped | 404 |

- `RecurringRuleResponse {id, description, amount, dayOfMonth, startsOn, endsOn, category}`, with `endsOn` nullable.
- `TransactionResponse` gains `ruleId`, nullable, and the status `SKIPPED`.
- `DELETE /api/transactions/{id}/settlement` changes nothing unless the transaction is settled, so it cannot reactivate a skipped one.

`description`, `amount`, `categoryId` and control characters follow the rules and messages of stage 2. New cases:

| Field or case | Rule | Message |
|---|---|---|
| `dayOfMonth` | required, 1 to 31 | `Informe um dia de 1 a 31.` |
| `startsOn` | required, 2000-01-01 to 2100-12-31 | `Informe uma data válida.` |
| `endsOn` | same range; `""` is refused, not read as "no end" | `Informe uma data válida.` |
| `endsOn` before `startsOn` | 400 on `endsOn` | `O fim não pode ser antes do início.` |
| no due date between them | 400 on `endsOn` | `Nenhum vencimento cai entre o início e o fim.` |
| missing rule | 404 | `Lançamento fixo não encontrado.` |
| deleting an occurrence | 409 | `Este lançamento vem de um fixo. Pule-o em vez de excluir.` |
| skipping a transaction without a rule | 409 | `Só é possível pular lançamentos fixos.` |
| skipping a settled one | 409 | `Desfaça o pagamento ou recebimento antes de pular.` |
| settling a skipped one | 409 | `Reative o lançamento antes de quitá-lo.` |

---

### Task 1: Create rules and generate occurrences

**Files:**
- Move to `shared/validation/`: `SupportedDate`, `SupportedDates` and `EmptyDateIsInvalid` from `transaction/validation/`
- Create: `shared/validation/FieldMessages.java` (receives `AMOUNT` and `DATE` from `TransactionMessages`), `backend/src/main/resources/db/migration/V4__create_recurring_rules.sql`
- Create in `recurrence/`: `controller/RecurringRuleController`, `service/RecurringRuleService`, `service/OccurrenceService`, `service/OccurrenceJob`, `repository/RecurringRuleRepository`, `model/RecurringRule`, `dto/RecurringRuleRequest`, `dto/RecurringRuleResponse`
- Modify: `category/service/CategoryService`, `transaction/service/TransactionService`, `transaction/model/Transaction`, `transaction/repository/TransactionRepository`, `transaction/dto/TransactionResponse`, `shared/config/TimeConfig` (`@EnableScheduling`), test `OpenApiTestConfiguration`
- Test: `recurrence/model/RecurringRuleTest`, `recurrence/RecurringRuleIT`, `recurrence/OccurrenceJobIT`, `MutableClock` (base test package)

**Interfaces (produces):**
- `CategoryService.requireUsable(UUID userId, UUID categoryId, Category current): Category`, moved from `TransactionService.usableCategory` with its two messages; `current` may be null.
- `RecurringRule.dueOn(YearMonth month): Optional<LocalDate>`, empty outside the start and end.
- `RecurringRuleRepository`, extending `Repository`: `findByIdAndUserId`, `findForUpdateByIdAndUserId` (pessimistic write, no fetch join), and `findOpenRuleKeys(LocalDate firstOfMonth): List<RuleKey>`, where `RuleKey(UUID id, UUID userId)` covers all users and is used only by the job.
- `OccurrenceService.generateMissing(UUID userId, UUID ruleId)`: locks the rule in its own transaction and inserts the months that do not exist; does nothing if the rule is gone.
- `OccurrenceJob.run()`: `@Scheduled(cron = "0 5 0 * * *", zone = "${app.time-zone}")`, also called on `ApplicationReadyEvent`.
- `Transaction.occurrence(UUID userId, UUID ruleId, YearMonth month, Category category, String description, BigDecimal amount, LocalDate dueOn): Transaction`; `getRuleId()`, `getReferenceMonth()`.
- Test `MutableClock extends Clock`, with `set(LocalDateTime local)` in `America/Sao_Paulo`.

`recurring_rules`: `id`, `user_id`, `category_id`, `type varchar(7)`, `description varchar(120)`, `amount numeric(12,2) CHECK (amount > 0)`, `day_of_month integer` between 1 and 31, `starts_on date NOT NULL`, `ends_on date` nullable and not before `starts_on`, `created_at`. Add `FOREIGN KEY (category_id, user_id, type) REFERENCES categories (id, user_id, type)`, `UNIQUE (id, user_id)` and an index on `user_id`.

`transactions` gains `rule_id uuid`, `reference_month date` (first day of the month, checked) and `adjusted boolean NOT NULL DEFAULT false`, with:
- `FOREIGN KEY (rule_id, user_id) REFERENCES recurring_rules (id, user_id) ON DELETE SET NULL (rule_id)`;
- `CONSTRAINT transactions_rule_month_key UNIQUE (rule_id, reference_month)`;
- `CHECK (rule_id IS NULL OR reference_month IS NOT NULL)`;
- `transactions_status_check` recreated to accept `SKIPPED`.

- [ ] Do the moves above without changing behavior. Run `./mvnw verify`; expect success and an unchanged `openapi.json`. Commit: `refactor(backend): share date and category checks`.
- [ ] Write `RecurringRuleTest` for `dueOn`:
  - day 31 gives `2027-02-28`, `2028-02-29`, `2027-03-31` and `2027-04-30`;
  - start `2026-12-21`, day 5: empty for `2026-12`, `2027-01-05` for `2027-01`;
  - end `2027-02-05`, day 5: `2027-02-05` is included; with end `2027-02-04` it is empty.
- [ ] Write `RecurringRuleIT`, with the clock at `2026-12-21T12:00`:
  - day 31 starting `2026-12-01` creates 12 pending transactions, from `2026-12-31` to `2027-11-30`, each with the rule's description, amount, category and `ruleId`;
  - day 5 starting `2026-12-21` creates 11, from `2027-01-05`; starting `2026-01-01` creates 12, from `2026-12-05`, and none before;
  - starting `2028-06-01` creates none;
  - at `2026-12-31T22:00`, the first occurrence of a rule that started earlier is in December 2026;
  - each row of the message table for the rule's fields answers 400 on its field and creates neither rule nor transactions;
  - an archived category is refused on create;
  - the list has the contract's order; without a session, 401;
  - with two users, Bia neither lists nor reads Ana's rule (404), and creating with Ana's category answers 400 on `categoryId`;
  - a direct SQL insert of a transaction pointing to another user's rule, or of a second one for the same rule and month, is rejected by the database.
- [ ] Write `OccurrenceJobIT`:
  - running at once after creation adds nothing; moving the clock to `2027-01-01` and running twice adds only December 2027;
  - a rule starting `2028-06-01` gets its first occurrence when the clock reaches July 2027;
  - a rule that ended gets none;
  - a rule whose category was archived still gets its new month;
  - two simultaneous calls of `generateMissing` for the same rule create each month once and both succeed;
  - if one rule fails (`@MockitoSpyBean` on `OccurrenceService`), the others are still processed and the failure is logged with the rule id, without description or amount.
- [ ] Run them; expect failures. Implement; `RecurringRuleService.create` saves the rule and its occurrences in one transaction. Expect success.
- [ ] Add `TransactionResponse.ruleId` and `RecurringRuleResponse.endsOn` to `NULLABLE`. Regenerate the contract and types, and add `ruleId: null` to the frontend fixtures. Run `./mvnw verify`, `npm test` and `npm run build`; expect success.
- [ ] Commit: `feat(backend): add recurring rules`.

### Task 2: Adjust and skip an occurrence

**Files:**
- Modify in `transaction/`: `controller/TransactionController`, `service/TransactionService`, `model/Transaction`, `model/TransactionStatus`, `validation/TransactionMessages`; `shared/exception/ConflictException` (constructor without a cause)
- Test: `transaction/SkipIT`, `recurrence/OccurrenceJobIT`

**Interfaces:**
- Consumes: `Transaction.getRuleId()`, `OccurrenceJob.run()`, `MutableClock`.
- Produces: the two `skip` endpoints; `TransactionStatus.SKIPPED`; `Transaction.isAdjusted()`. `Transaction.update` sets `adjusted` when the transaction has a rule and the description, amount (by `compareTo`), due date or category changed.

- [ ] Write `SkipIT`:
  - skipping sets `SKIPPED` with a null `settledOn`; reactivating returns to `PENDING`; repeating either answers 200;
  - each 409 of the message table answers with its detail and changes nothing;
  - undoing the settlement of a skipped transaction leaves it skipped, and reactivating a settled one leaves it settled;
  - editing one occurrence changes neither the rule nor the other months;
  - saving an occurrence without changes leaves `adjusted` false, and changing any one of the four values sets it (read by SQL); a transaction without a rule is never marked;
  - with two users, Bia gets 404 when skipping and reactivating Ana's occurrence, which stays unchanged.
- [ ] Add to `OccurrenceJobIT`: after skipping March and moving April's due date into May, the job creates neither March nor April again.
- [ ] Run them; expect failures. Implement, with the existing row lock on both new writes. Expect success.
- [ ] Regenerate the contract and types. Run `./mvnw verify` and `npm run build`; expect success.
- [ ] Commit: `feat(backend): adjust and skip occurrences`.

### Task 3: Edit and delete rules

**Files:**
- Modify: `recurrence/controller/RecurringRuleController`, `recurrence/service/RecurringRuleService`, `recurrence/service/OccurrenceService`, `transaction/repository/TransactionRepository`
- Create: `docs/adr/0007-stored-occurrences.md`
- Test: `recurrence/RecurringRuleUpdateIT`, `recurrence/RecurringRuleConcurrencyIT`

**Interfaces:**
- Consumes: everything Task 1 produces; `RowLock` and `awaitWaiters` from `TransactionConcurrencyIT`, moved to a shared test helper that takes the table name.
- Produces: `PUT` and `DELETE` of the contract.
  - `TransactionRepository.findReplaceableForUpdate(UUID userId, UUID ruleId, LocalDate fromMonth): List<Transaction>`: pending, unadjusted, reference month from `fromMonth` on, ordered by reference month, locked. The conditions are in the query, so PostgreSQL checks them again after waiting for a lock.
  - `TransactionRepository.findRemovableForUpdate`, with the same parameters and order, for deleting the rule: pending or skipped, adjusted or not.

An update locks the rule first, then the occurrences. For each replaceable occurrence, `rule.dueOn(referenceMonth)` gives the new due date, or empty when it must be removed. The missing months are generated afterwards.

- [ ] Write `RecurringRuleUpdateIT`, with a rule of day 10 created at `2026-12-21` starting `2026-12-01`, and the clock then moved to `2027-02-15`:
  - changing amount, description, day and category updates February 2027 on, and leaves December and January, although still pending, as they were;
  - in that range, a settled, a skipped and an adjusted occurrence keep all their values;
  - changing the day from 10 to 31 gives `2027-02-28` and `2027-03-31`;
  - ending at `2027-06-30` removes the pending ones from July on and keeps an adjusted one in August; removing the end brings the missing months back, once each;
  - moving the start to `2027-04-01` removes February and March;
  - switching to a category of the other type changes the type of the updated occurrences;
  - the rule may keep its archived category, but not switch to one;
  - an invalid request changes nothing.
- [ ] In the same file, for delete: the pending and skipped from February on are gone, adjusted included; December, January and a settled one in March remain with `ruleId` null and can then be deleted; a second delete answers 404.
- [ ] With two users, Bia's `PUT` and `DELETE` answer 404, and Ana's rule and occurrences stay unchanged.
- [ ] Write `RecurringRuleConcurrencyIT`:
  - an occurrence settled by a transaction that commits while the rule's `PUT` waits for the row stays settled, with its old amount;
  - with a month still missing, `generateMissing` that waits for the rule while another connection changes its amount creates that month with the new amount;
  - `generateMissing` that waits while another connection deletes the rule ends without error and creates nothing.
- [ ] Run them; expect failures. Implement. Expect success.
- [ ] Write ADR 0007 in Portuguese: occurrences are stored rows and not computed on reading, so that each month can be paid, adjusted or skipped; skip instead of delete; the job is the one query across users, and it reads only ids.
- [ ] Regenerate the contract and types. Run `./mvnw verify` and `npm run build`; expect success.
- [ ] Commit: `feat(backend): edit and delete recurring rules`.

### Task 4: Recurring rule screens

**Files:**
- Create in `frontend/src/`: `api/recurringRules.ts`, `features/recurring/RecurringRulesPage.tsx`, `features/recurring/RecurringRuleFormPage.tsx`, `features/recurring/useRecurringRules.ts`
- Extract from `features/transactions/TransactionFormPage.tsx`: `features/categories/CategoryChoice.tsx`, `features/categories/TypeChoice.tsx`, `components/DeleteSection.tsx`
- Modify: `App.tsx`, `layout/AppLayout.tsx`, `features/categories/useCategories.ts`, `lib/dates.ts`
- Test: `features/recurring/RecurringRulesPage.test.tsx`, `features/recurring/RecurringRuleFormPage.test.tsx`

**Interfaces (produces):**
- `type RecurringRule = components['schemas']['RecurringRuleResponse']`; keys `['recurring-rules']` and `['recurring-rule', id]`, the latter with `gcTime: 0` as in `useTransaction`.
- `DeleteSection({ question, onDelete, onDeleted })`, with the confirmation, focus and error behavior it has today.
- Writing a rule invalidates both rule keys, `['transactions']` and `['transaction']`. Writing a category also invalidates both rule keys.

| Route | Screen |
|---|---|
| `/fixos` | list, linked as `Fixos` between `Lançamentos` and `Categorias` |
| `/fixos/novo` | creation form |
| `/fixos/:id` | edit form with delete |

- [ ] Extract the three components. Run `npm test`; expect success with no test changed. Commit: `refactor(frontend): share transaction form parts`.
- [ ] Write `RecurringRulesPage.test.tsx`:
  - each row shows description, `Entrada` or `Saída`, category, amount, `Todo dia 5` and the period: `Desde 21/12/2026`, or `De 21/12/2026 a 30/06/2027` when it has an end;
  - rules whose end is before today sit in a collapsed `Encerrados` section;
  - no rules shows `Nenhum lançamento fixo.`; loading, a failed load (`Não foi possível carregar os lançamentos fixos.`) and a failed refresh behave as on the transaction list.
- [ ] Write `RecurringRuleFormPage.test.tsx`:
  - fields `Tipo`, `Descrição`, `Valor`, `Dia do vencimento`, `Categoria`, `Início` (today by default) and `Fim (opcional)`;
  - creating sends `amount` as a string and `dayOfMonth` as a number, omits an empty `endsOn`, and returns to `/fixos`;
  - an invalid amount, or a day that is not a whole number from 1 to 31, shows its message and sends nothing;
  - a half-typed end (`validity.badInput`) shows `Informe uma data válida.` and sends nothing, instead of saving a rule without an end;
  - the day field has the hint `Em meses mais curtos, vale o último dia.`;
  - editing loads the values and shows `A mudança vale para os lançamentos pendentes deste mês em diante, menos os que você ajustou.`;
  - API field errors appear on their fields, and the first is focused;
  - `Excluir` asks `Excluir este fixo? Os lançamentos pendentes e pulados deste mês em diante também serão excluídos.`; confirming returns to `/fixos`;
  - an unknown id shows `Lançamento fixo não encontrado.` with a link back.
- [ ] Run `npm test`; expect failures. Implement, usable at 360 px wide and by keyboard. Expect success, then run lint and build.
- [ ] Commit: `feat(frontend): add recurring rule screens`.

### Task 5: Occurrences on the transaction screens

**Files:**
- Create: `frontend/src/features/transactions/SkipButton.tsx`
- Modify: `frontend/src/api/transactions.ts`, and in `features/transactions/`: `TransactionsPage.tsx`, `SettlementButton.tsx`, `TransactionFormPage.tsx`, `useTransactions.ts`
- Test: `TransactionsPage.test.tsx`, `TransactionFormPage.test.tsx`

**Interfaces:**
- Consumes: the `skip` endpoints, `ruleId`, `DeleteSection`, `useRestoreFocus`.
- Produces: `skipTransaction(id: string)` and `unskipTransaction(id: string)`, both `Promise<Transaction>`. `useTransactionMutation` also refreshes after a 409, since the screen is then outdated.

- [ ] Add to `TransactionsPage.test.tsx`:
  - an occurrence shows the text `Fixo`; an ordinary transaction does not;
  - a pending occurrence offers `Pular`, and skipping it shows `Pulado` with only `Reativar`; reactivating brings back `Pendente` and both buttons;
  - neither a settled occurrence nor an ordinary transaction offers `Pular`;
  - button names include the description; the button is disabled while its request runs and the focus returns to the row's button afterwards;
  - a 409 shows the detail in the row and refreshes the list; a 404 behaves as in settling.
- [ ] Add to `TransactionFormPage.test.tsx`: an occurrence shows `Este lançamento vem de um fixo. A mudança vale só para ele.` with the link `Ver o fixo` to `/fixos/{ruleId}`, and has no `Excluir`; an ordinary transaction is unchanged.
- [ ] Run `npm test`; expect failures. Implement. Expect success, then run lint and build.
- [ ] Commit: `feat(frontend): skip and adjust occurrences`.

### Task 6: Verification and delivery

**Files:** Modify `README.md`.

- [ ] README: update the status, check stage 3 in the roadmap, add `recurrence/` to the structure, and describe `/fixos` and skipping.
- [ ] Start a temporary PostgreSQL container, the API and Vite on free ports, leaving the user's database and processes alone. In a browser: create a salary and a rent on day 31, browse to February, adjust one month, skip another, pay one, edit the rule and confirm that those three did not change, end the rule, restart the API and confirm that nothing is duplicated, delete the rule. Repeat the main path at 360 px and with the keyboard only.
- [ ] Run `./mvnw verify`, `npm run api:types` followed by `git diff --exit-code`, `npm run lint`, `npm test` and `npm run build`; expect success.
- [ ] Commit: `docs: document recurring stage`.
- [ ] With the repository owner's approval, push and open a pull request with `Closes #10` and `Closes #11`. Expect `backend` and `frontend` green. After the owner merges it, tag `v0.4.0` on the merge commit.
