# Stage 0: Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A public repository where backend, frontend and database run locally, are tested, and are checked by CI.

**Architecture:** One repository with `backend/` (Spring Boot API) and `frontend/` (Vite SPA). Vite proxies `/api` and `/actuator` to port 8080, so the browser sees a single origin. PostgreSQL runs through Compose locally and Testcontainers in tests.

**Tech Stack:** Java 21, Spring Boot 4.2.0, Maven Wrapper, PostgreSQL 18, Flyway, React, TypeScript, Vite, TanStack Query, Tailwind, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-17-personal-finance-design.md`

## Global Constraints

- Code, tables and commits in English (Conventional Commits); UI and docs in Portuguese.
- Base package `com.personalfinance`, organized by feature.
- No secrets, real financial data or personal email in the repository; commits use the GitHub `noreply` address.
- Frontend tool versions are those pinned by the current `create-vite` `react-ts` template, so TypeScript and ESLint stay compatible.
- Spring Security enters in stage 1, not here.

## Review Focus

1. Backend stopped: the page says "Servidor indisponível" instead of loading forever (Task 3).
2. Database down: health returns 503 with `{"status":"DOWN"}`, shown as unavailable (Task 3).
3. Clone on Linux after a Windows commit: `mvnw` keeps LF endings and its executable bit (Tasks 1 and 2).
4. Port 5432 already in use: the port is configurable through `POSTGRES_PORT` (Task 2).
5. No `.env` file: Compose and the backend work with matching development defaults (Task 2).

---

### Task 1: Repository baseline

**Files:** Create `.gitignore`, `.gitattributes`, `.editorconfig`, `LICENSE` (MIT), `README.md` (title, purpose, status).

- [ ] Set repo-local `user.name` and `user.email` (`<id>+<login>@users.noreply.github.com`, from `gh api user`).
- [ ] `.gitattributes`: `* text=auto`, `mvnw text eol=lf`, `*.sh text eol=lf`, `*.cmd text eol=crlf`. `.gitignore`: `target/`, `node_modules/`, `dist/`, `.env`, IDE files, `.claude/settings.local.json`.
- [ ] Commit to `main`: `docs: add project design and stage 0 plan`.
- [ ] `gh repo create personal-finance --public --source . --push`.
- [ ] Create milestones for stages 0 to 6, and one issue per deliverable in the spec's stage table.
- [ ] Verify: `git log --format='%ae'` shows only the `noreply` address; `gh repo view` shows `PUBLIC`.
- [ ] Create branch `feat/foundation`.

### Task 2: Backend and database

**Files:** Create `compose.yaml`, `.env.example`, `backend/` (from start.spring.io: web, data-jpa, validation, actuator, flyway, postgresql, testcontainers), `backend/src/main/resources/application.yaml`, `backend/src/main/resources/db/migration/V1__create_users.sql`. Test: `backend/src/test/java/com/personalfinance/FoundationIT.java`.

**Produces:** `GET /actuator/health` returning `{"status":"UP"}`; table `users`.

- [ ] Generate the project; confirm `mvnw` is committed with mode `100755`. Configure Failsafe so `verify` runs `*IT` classes.
- [ ] Write the failing test in `FoundationIT`, using a Testcontainers PostgreSQL with `@ServiceConnection` and a random port:
  - `healthIsUp()`: `/actuator/health` responds 200 with `status` equal to `UP`.
  - `emailIsUniqueIgnoringCase()`: inserting `ana@example.com` and then `ANA@example.com` throws `DuplicateKeyException`.
- [ ] Run `./mvnw verify`; expect a failure because `users` does not exist.
- [ ] Write `V1__create_users.sql`: `id uuid` primary key default `gen_random_uuid()`, `name varchar(120)`, `email varchar(254)`, `password_hash varchar(255)`, `created_at timestamptz` default `now()`, all `NOT NULL`; unique index on `lower(email)`.
- [ ] Configure `ddl-auto: validate`, `open-in-view: false`, only `health` exposed, datasource from `POSTGRES_*` with defaults `personal_finance` / `personal_finance` / `localhost:5432`.
- [ ] `compose.yaml`: `postgres:18-alpine`, same defaults, `127.0.0.1:${POSTGRES_PORT:-5432}:5432`, named volume at `/var/lib/postgresql`, `pg_isready` healthcheck.
- [ ] Run `./mvnw verify`; expect success. Run `docker compose up -d --wait`, start the app without `.env`, and confirm health is `UP`.
- [ ] Commit: `feat(backend): add Spring Boot API with PostgreSQL`.

### Task 3: Frontend

**Files:** Create `frontend/` (`create-vite`, `react-ts`), `frontend/src/api/health.ts`, `frontend/src/features/status/ServerStatus.tsx`. Test: `frontend/src/features/status/ServerStatus.test.tsx`.

**Consumes:** `GET /actuator/health`.
**Produces:** `fetchHealth(): Promise<boolean>`; component `ServerStatus`.

- [ ] Scaffold; remove demo content; add Tailwind, TanStack Query, Vitest, Testing Library; add a `test` script that runs once; set `lang="pt-BR"` and the proxy for `/api` and `/actuator`.
- [ ] Write failing tests with a stubbed `fetch`:
  - pending: shows "Verificando servidor..."
  - 200 `{"status":"UP"}`: shows "Servidor online"
  - 503 `{"status":"DOWN"}`: shows "Servidor indisponível"
  - rejected fetch: shows "Servidor indisponível"
- [ ] Run `npm test`; expect failures because `ServerStatus` does not exist.
- [ ] Implement with `useQuery`: `retry: false`, `refetchInterval: 10_000`, text in an element with `role="status"`.
- [ ] Run `npm run lint`, `npm test`, `npm run build`; expect success.
- [ ] With the backend running, confirm "Servidor online" in the browser; stop it and confirm "Servidor indisponível".
- [ ] Commit: `feat(frontend): add React app with server status`.

### Task 4: CI and GitHub templates

**Files:** Create `.github/workflows/ci.yml`, `.github/dependabot.yml`, `.github/pull_request_template.md`, `.github/ISSUE_TEMPLATE/{feature,bug}.yml`.

**Produces:** required checks named `backend` and `frontend`.

- [ ] `ci.yml`: on pull requests and pushes to `main`, `permissions: contents: read`; job `backend` runs `./mvnw -B verify` on Temurin 21; job `frontend` runs `npm ci`, lint, test and build on Node LTS. Cache Maven and npm.
- [ ] Dependabot: weekly for `maven`, `npm` and `github-actions`, grouping minor and patch updates.
- [ ] Commit: `ci: add build and test workflow`.

### Task 5: Documentation and delivery

**Files:** Modify `README.md`. Create `CLAUDE.md`, `docs/adr/0001-modular-monolith.md`, `docs/adr/0002-session-authentication.md`, `docs/adr/0003-card-expenses-by-due-month.md`.

- [ ] README: purpose, stack, prerequisites, commands to run and test, structure, roadmap. `CLAUDE.md`: commands, conventions and the financial rules' location.
- [ ] Follow the README from a fresh clone; fix anything that does not work as written.
- [ ] Commit, push, and open a pull request linked to the stage 0 issues. Expect `backend` and `frontend` green.
- [ ] Protect `main`: pull request required, both checks required, no force pushes, no required approvals (single maintainer).
- [ ] Ask the repository owner to review and merge; then tag `v0.1.0`.
