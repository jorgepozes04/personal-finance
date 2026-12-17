# Stage 1: Access Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A person can create an account, log in, and log out, and everything else in the application requires a session.

**Architecture:** Spring Security form login exposed as `/api/auth/*`, with the session on the server and an `HttpOnly` cookie. The security filters handle session fixation, CSRF rotation and logout, so no controller touches the session. The frontend treats `GET /api/auth/me` as the source of truth for who is logged in, and React Router guards the private routes.

**Tech Stack:** Spring Boot 4.2.0, Spring Security, PostgreSQL; React, TypeScript, React Router, TanStack Query, Tailwind + shadcn/ui, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-17-personal-finance-design.md` (also `docs/adr/0002-session-authentication.md`)

**Issues:** #4 (Tasks 1, 2 and 4), #5 (Task 2), #6 (Tasks 3 and 4).

## Global Constraints

- Code, tables and commits in English (Conventional Commits); UI, API messages and docs in Portuguese.
- Base package `com.personalfinance`, organized by feature. Backend integration tests end in `IT`.
- Never edit `V1__create_users.sql`. This stage needs no migration.
- "Spring Security, sessão em cookie `HttpOnly`, proteção CSRF": no token in `localStorage` or `sessionStorage`.
- No secrets, real data or personal email; tests use `@example.com`.
- New dependencies: the version managed by Spring Boot, or the current stable npm release.

## Out of Scope

- Password recovery, login rate limiting and shared sessions: required before opening registration in the cloud. Sessions live in memory, so restarting the API logs everyone out.
- OpenAPI with generated types: enters at the start of stage 2, when the contract grows. Stage 1 has only two JSON shapes, typed by hand.

## Review Focus

1. A second person logs in on the same browser: no cached data from the first person appears (Task 4).
2. Logging in again right after logging out: works, although logout clears the CSRF cookie (Tasks 2 and 3).
3. `" Ana@Example.com "` at registration and `ana@example.com` at login are the same account (Tasks 1 and 2).
4. Password with accents: 40 times `ç` is 80 bytes, above the BCrypt limit of 72; answers 400, not 500 (Task 1).
5. API stopped while the page opens: shows an error with retry, not the login screen (Task 4).

## API Contract

| Request | Success | Failure |
|---|---|---|
| `POST /api/auth/register`, JSON `{name, email, password}` | 201 `{id, name, email}`, no session | 400 with `errors`, 409 |
| `POST /api/auth/login`, form-encoded `email`, `password` | 204 and session cookie | 401 |
| `POST /api/auth/logout` | 204 | |
| `GET /api/auth/me` | 200 `{id, name, email}` | 401 |

Error bodies from controllers are `application/problem+json`. Validation adds `errors`, an object from field name to message. A write without a CSRF token answers 403. Every response renders the `XSRF-TOKEN` cookie; writes send it back as `X-XSRF-TOKEN`.

---

### Task 1: Registration

**Files:**
- Modify: `backend/pom.xml` (`spring-boot-starter-security`), `backend/src/test/java/com/personalfinance/TestcontainersConfiguration.java` (make it public)
- Create in `backend/src/main/java/com/personalfinance/`: `user/User.java`, `user/UserRepository.java`, `user/Emails.java`, `auth/SecurityConfig.java`, `auth/AuthController.java`, `auth/RegistrationService.java`, `auth/RegisterRequest.java`, `auth/UserResponse.java`, `auth/EmailAlreadyUsedException.java`, `web/MaxUtf8Bytes.java`, `web/ApiExceptionHandler.java`
- Test: `backend/src/test/java/com/personalfinance/ApiClient.java`, `backend/src/test/java/com/personalfinance/auth/RegistrationIT.java`

**Interfaces (produces):**
- `Emails.normalize(String): String`: null-safe, trims, lowercases with `Locale.ROOT`.
- `UserRepository extends JpaRepository<User, UUID>` with `Optional<User> findByEmail(String normalizedEmail)`.
- `record RegisterRequest(String name, String email, String password)`; `record UserResponse(UUID id, String name, String email)`.
- `RegistrationService.register(RegisterRequest): User`.
- Beans `SecurityFilterChain` and `PasswordEncoder` (`PasswordEncoderFactories.createDelegatingPasswordEncoder()`).
- Test helper `ApiClient(int port)`: one instance is one browser. It wraps `java.net.http.HttpClient` with its own `CookieManager`, and has `get(path)`, `postJson(path, json)`, `postForm(path, Map<String, String>)`, `postWithoutCsrf(path)`, all returning `HttpResponse<String>`, and `cookie(name): Optional<HttpCookie>`. The `post*` methods send `X-XSRF-TOKEN`, first calling `GET /api/auth/me` when the cookie is missing.

- [ ] Create branch `feat/access` from an updated `main` and commit this plan: `docs: add stage 1 plan`.
- [ ] Add the dependency, the public modifier and `ApiClient`. Write `RegistrationIT` (random port; a unique email per test instead of cleanup):
  - `createsAccount()`: 201; body has `id`, `name`, `email` and contains no `password`; the stored `password_hash` starts with `{bcrypt}`; `GET /api/auth/me` is still 401.
  - `normalizesNameAndEmail()`: `" Ana "` and `" Ana-<uuid>@Example.com "` are stored as `Ana` and `ana-<uuid>@example.com`.
  - `rejectsDuplicateEmailIgnoringCase()`: the second registration, in uppercase, is 409 with `detail` `Já existe uma conta com este e-mail.`
  - `reportsInvalidFields()`: blank name, email `ana`, password `1234567` gives 400 and `errors` with exactly the keys `name`, `email`, `password`.
  - `rejectsPasswordAboveBcryptLimit()`: `"ç".repeat(40)` gives 400 with `errors.password` `A senha é longa demais.`
  - `requiresCsrfToken()`: `postWithoutCsrf("/api/auth/register")` is 403.
- [ ] Run `./mvnw verify -Dit.test=RegistrationIT`; expect failures because the endpoint does not exist.
- [ ] Implement `User` (maps `users`; `created_at` is read-only, filled by the database) and `RegisterRequest`, which normalizes name and email in its compact constructor so validation sees the final values:

  | Field | Rule | Message |
  |---|---|---|
  | name | `@NotBlank` | `Informe seu nome.` |
  | name | at most 120 characters | `O nome deve ter no máximo 120 caracteres.` |
  | email | `@NotBlank`, `@Email`, at most 254 characters | `Informe um e-mail válido.` |
  | password | `@NotNull`, at least 8 characters | `A senha deve ter pelo menos 8 caracteres.` |
  | password | `@MaxUtf8Bytes(72)`, a custom constraint that accepts null | `A senha é longa demais.` |

- [ ] Implement `RegistrationService`: `saveAndFlush`, translating `DataIntegrityViolationException` to `EmailAlreadyUsedException`. The unique index is the only duplicate check, so simultaneous requests also get 409.
- [ ] Implement `ApiExceptionHandler` (`@RestControllerAdvice` extending `ResponseEntityExceptionHandler`): 409 and the `errors` property, one message per field.
- [ ] Implement `SecurityConfig`: `csrf(csrf -> csrf.spa())`; permit `POST /api/auth/register`, `/actuator/health` and `DispatcherType.ERROR` (otherwise a 500 would surface as 401); authenticate any other request; entry point `HttpStatusEntryPoint(UNAUTHORIZED)`.
- [ ] Run `./mvnw verify`; expect success, including `FoundationIT` (health stays public).
- [ ] Commit: `feat(backend): add user registration`.

### Task 2: Login, logout and user isolation

**Files:**
- Create in `backend/src/main/java/com/personalfinance/auth/`: `AuthenticatedUser.java`, `DatabaseUserDetailsService.java`; also `docs/adr/0004-user-data-isolation.md`
- Modify: `auth/SecurityConfig.java`, `auth/AuthController.java`, `backend/src/main/resources/application.yaml`
- Test: `backend/src/test/java/com/personalfinance/auth/SessionIT.java`

**Interfaces:**
- Consumes: `ApiClient`, `UserRepository.findByEmail`, `Emails.normalize`, `UserResponse` (Task 1).
- Produces: `AuthenticatedUser implements UserDetails, CredentialsContainer`, with `id(): UUID`, `name(): String`, `getUsername()` returning the email, and the password hash erased after authentication. From stage 2 on, controllers receive it through `@AuthenticationPrincipal` and pass `id()` to every query.

- [ ] Write `SessionIT`:
  - `logsInAndIdentifiesUser()`: login is 204; `Set-Cookie` for `JSESSIONID` contains `HttpOnly` and `SameSite=Lax`; `me` is 200 with that user's data.
  - `acceptsEmailWithDifferentCaseAndSpaces()`: login with `" ANA-<uuid>@EXAMPLE.COM "` is 204.
  - `doesNotRevealWhetherEmailExists()`: wrong password and unknown email both give 401 with identical bodies.
  - `changesSessionIdOnLogin()`: logging in again with the same client changes `JSESSIONID`.
  - `logoutEndsSession()`: logout is 204; replaying the old `JSESSIONID` in a new client gives 401 on `me`.
  - `canLogInAgainAfterLogout()`: login, logout, login, `me` is 200.
  - `logoutRequiresCsrfToken()`: 403, and `me` is still 200.
  - `sessionsAreIsolated()`: two clients logged in as Ana and Bia each receive only their own `id` from `me`, in interleaved calls.
  - `protectsUnknownApiPaths()`: anonymous `GET /api/anything` is 401; authenticated is 404.
- [ ] Run `./mvnw verify -Dit.test=SessionIT`; expect failures because login does not exist.
- [ ] Configure `formLogin`: processing URL `/api/auth/login`, username parameter `email`, success 204. For failure use `AuthenticationEntryPointFailureHandler` with the 401 entry point; it rethrows internal errors, so a database outage is not reported as a wrong password.
- [ ] Configure `logout`: URL `/api/auth/logout`, success 204.
- [ ] Add `me` to `AuthController`, and to `application.yaml`: `server.servlet.session.timeout: 7d`, `cookie.http-only: true`, `cookie.same-site: lax`.
- [ ] Write ADR 0004 in Portuguese, in the format of the others. Decision: every owned table has `user_id NOT NULL` referencing `users`; every repository query receives the user id; the id comes only from the session, never from the request; another user's resource answers 404, as if it did not exist; each feature includes a test with two users.
- [ ] Run `./mvnw verify`; expect success.
- [ ] Commit: `feat(backend): add session login and logout`.

### Task 3: Frontend API client and UI base

**Files:**
- Create: `frontend/src/api/client.ts`, `frontend/src/api/auth.ts`, `frontend/src/components/ui/{button,input,label,card}.tsx` and `frontend/src/lib/utils.ts` (generated by shadcn)
- Modify: `frontend/package.json`, `frontend/vite.config.ts` and `frontend/tsconfig.app.json` (alias `@/*` to `src/*`, using `paths` without `baseUrl`), `frontend/src/index.css`, `frontend/.oxlintrc.json` (disable `react/only-export-components` for `src/components/ui/**`)
- Test: `frontend/src/api/client.test.ts`

**Interfaces (produces):**
- `class ApiError extends Error { status: number; detail?: string; fieldErrors: Record<string, string> }`
- `apiFetch<T>(path: string, init?: RequestInit): Promise<T>`: 10 s timeout; 204 and empty bodies resolve to `undefined`; any non-2xx throws `ApiError`, even if its body is not JSON; network failures propagate unchanged.
- In `auth.ts`: `type User = { id: string; name: string; email: string }`; `fetchMe(): Promise<User | null>` (401 becomes `null`, other errors propagate); `register(input: { name: string; email: string; password: string }): Promise<User>`; `login(input: { email: string; password: string }): Promise<void>` (sends `URLSearchParams`); `logout(): Promise<void>`.

- [ ] Install `react-router` and, for development, `@testing-library/user-event`. Configure the alias, run `npx shadcn@latest init` and add `button input label card`. Confirm `npm run lint`, `npm test` and `npm run build` still pass.
- [ ] Write `client.test.ts` with a stubbed `fetch`, clearing `document.cookie` between tests:
  - GET does not send `X-XSRF-TOKEN`.
  - POST with cookie `XSRF-TOKEN=abc` sends `X-XSRF-TOKEN: abc`.
  - POST without the cookie first calls `GET /api/auth/me`, then sends the token that call stored, even though the call answered 401.
  - 400 with `{"errors":{"email":"Informe um e-mail válido."}}` throws `ApiError` with that `fieldErrors.email`.
  - 502 with an HTML body throws `ApiError` with status 502 and empty `fieldErrors`.
  - 204 resolves to `undefined`.
  - `fetchMe` returns `null` on 401 and rejects on 500.
- [ ] Run `npm test`; expect failures because `client.ts` does not exist. Implement; expect success.
- [ ] Run `npm run lint` and `npm run build`; expect success.
- [ ] Commit: `feat(frontend): add API client and UI components`.

### Task 4: Access screens and base layout

**Files:**
- Create in `frontend/src/`: `queryClient.ts`, `features/auth/useSession.ts`, `features/auth/RequireAuth.tsx`, `features/auth/AuthLayout.tsx`, `features/auth/LoginPage.tsx`, `features/auth/RegisterPage.tsx`, `layout/AppLayout.tsx`, `features/home/HomePage.tsx`, `features/errors/NotFoundPage.tsx`, `features/errors/ErrorPage.tsx`
- Modify: `App.tsx` (routes), `main.tsx`
- Test: `App.test.tsx`

**Interfaces:**
- Consumes: everything `auth.ts` and `client.ts` produce (Task 3); `ServerStatus`.
- Produces: `createQueryClient(): QueryClient`, keeping `networkMode: 'always'`; `useSession()`, a query with key `['session']`, `fetchMe` and `retry: false`; `AppLayout`, which renders an `Outlet` where later stages add their pages. `App` contains the routes but not the router, so tests wrap it in `MemoryRouter`.

| Route | Access | Screen |
|---|---|---|
| `/entrar` | anonymous; a logged-in user goes to `/` | `LoginPage` in `AuthLayout` |
| `/cadastro` | same | `RegisterPage` in `AuthLayout` |
| `/` | session | `HomePage` in `AppLayout` |
| anything else | public | `Página não encontrada` with a link to `/` |

- [ ] Write `App.test.tsx`, rendering `App` with a new `createQueryClient()` and a `fetch` stub that answers by method and path:
  - Anonymous at `/`: shows the heading `Entrar`.
  - Session pending: shows `Carregando...` and no login form.
  - `me` answers 500 or rejects: shows `Não foi possível conectar ao servidor.` and a `Tentar novamente` button that loads the app once the API recovers; no login form.
  - Login success: shows `Olá, Ana`.
  - Login 401: shows `E-mail ou senha incorretos.` in `role="alert"` and keeps the typed email.
  - Login network failure: shows `Não foi possível concluir. Tente novamente.`
  - Registration success: calls `register`, then `login`, and shows `Olá, Ana`.
  - Registration succeeds but the automatic login fails: goes to `/entrar` with `Conta criada. Entre para continuar.`
  - Registration 400: the field message appears and is linked to its input by `aria-describedby`, with `aria-invalid="true"`.
  - Registration 409: shows `Já existe uma conta com este e-mail.`
  - During submission the button is disabled, so a double click sends one request.
  - `Sair`: shows `Entrar`, and a query previously cached under `['probe']` is gone.
  - Logout failure: the user stays logged in and sees `Não foi possível sair. Tente novamente.`
  - Any query that fails with `ApiError` 401 takes the user to `Entrar`.
  - Unknown route: shows `Página não encontrada`.
- [ ] Run `npm test`; expect failures because the screens do not exist.
- [ ] Implement `createQueryClient`: the `QueryCache` and `MutationCache` `onError` handlers set `['session']` to `null` on `ApiError` 401. On login, invalidate `['session']`; on successful logout, call `clear()` and then set `['session']` to `null`.
- [ ] Implement the screens. Every input has a visible label; `autocomplete` is `name`, `email`, `current-password` or `new-password`; the password hint is `Mínimo de 8 caracteres`. Forms use `noValidate`, so messages come from the API in Portuguese. `RequireAuth` stores the requested location and login returns to it.
- [ ] Implement `AppLayout`: header with the product name, navigation with only `Início`, the user's name and `Sair`, usable at 360 px wide. Do not add links to future stages. `ServerStatus` moves to `AuthLayout`. `ErrorPage` is the fallback of an error boundary around the routes: `Algo deu errado.` with a `Recarregar` button.
- [ ] Run `npm run lint`, `npm test`, `npm run build`; expect success.
- [ ] Commit: `feat(frontend): add access screens and base layout`.

### Task 5: Verification and delivery

**Files:** Modify `README.md`, `docs/adr/0002-session-authentication.md`.

- [ ] README: update the status and technologies, check stage 1 in the roadmap, and describe what opens at `http://localhost:5173` (login screen with "Servidor online", link to create an account). ADR 0002: remove "implementação prevista para a etapa 1".
- [ ] With Compose, the API and Vite running, check in a browser: register, reload and remain logged in, log out, log in again, log in as a second user, restart the API and confirm the next action leads to login, stop the API and confirm the error screen. Check 360 px width and keyboard-only use.
- [ ] Confirm in the developer tools that `JSESSIONID` is `HttpOnly` and that `localStorage` and `sessionStorage` hold no credentials.
- [ ] Run `./mvnw verify` in `backend/` and `npm run lint`, `npm test`, `npm run build` in `frontend/`; expect success.
- [ ] Commit (`docs: document access stage`), push, and open a pull request with `Closes #4`, `Closes #5` and `Closes #6`. Expect `backend` and `frontend` green.
- [ ] Ask the repository owner to review and merge; then tag `v0.2.0` on the merge commit.
