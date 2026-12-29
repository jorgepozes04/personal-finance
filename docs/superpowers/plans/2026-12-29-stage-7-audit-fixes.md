# Etapa 7: correções da auditoria técnica — plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Corrigir os problemas da auditoria de 2026-12-29: erros de concorrência viram 409; edições concorrentes são detectadas por versão; as consultas lentas e os índices que faltam são corrigidos; o frontend fica mais leve e resiliente; a aplicação ganha as proteções necessárias para ser publicada; duplicação e código morto são removidos.

**Architecture:** As mudanças seguem os padrões atuais:
- **Backend:** pacotes por funcionalidade (ADR 0006), bloqueio pessimista nas escritas e `ApiExceptionHandler` para traduzir exceções em `ProblemDetail`.
- **Versão:** a versão do conteúdo editável é uma coluna nova, incrementada pelo domínio e comparada sob o bloqueio de linha.
- **Proteções:** ficam no Spring Security, com limites em memória configuráveis, e no nginx, que é a borda.
- **Migrações:** nenhuma migração existente muda. Entram duas novas, V7 e V8.

**Tech Stack:** Java 21, Spring Boot 4.2, Spring Security 7, Hibernate 7, PostgreSQL 18, Flyway, Testcontainers; React 19, TypeScript 7, TanStack Query 5, Vitest; nginx 1.31; Playwright.

**Spec:** `docs/superpowers/specs/2026-12-17-personal-finance-design.md` (regras financeiras). Os achados vêm do relatório `.superpowers/audit/2026-12-29-relatorio.md` e dos relatórios detalhados na mesma pasta (`audit-1-finance.md` … `audit-5-infra.md`). Essa pasta fica fora do Git. Os identificadores (A-1, F2, W3…) apontam para eles.

## Global Constraints

- Código, tabelas e commits em inglês; interface, mensagens ao usuário e documentação em português.
- Conventional Commits. A cada commit, rodar os testes da parte tocada. Usar `git add` com caminhos explícitos, nunca `git add -A` ou `git add .`.
- Nunca alterar uma migração Flyway existente (V1 a V6). As novas são `V7__add_versions.sql` e `V8__add_query_indexes.sql`.
- Dinheiro é sempre `BigDecimal` e `NUMERIC(12,2)`. Antes de mexer em valores, faturas ou recorrência, ler a spec e escrever o teste primeiro.
- Pacotes por funcionalidade sob `com.personalfinance`, com as camadas dentro de cada uma. O código comum vai em `shared`. Testes de integração do backend terminam em `IT`.
- Não adicionar dependências ao `pom.xml` nem aos `package.json`.
- Depois de mudar controladores ou DTOs:
  1. em `backend/`: `./mvnw verify -Dit.test=OpenApiContractIT -Dopenapi.update=true`;
  2. em `frontend/`: `npm run api:types`;
  3. commitar `backend/openapi.json` e `frontend/src/api/schema.d.ts` junto.
- O Vitest precisa ser executado assim, no Bash: `cd / && cd /c/Users/jorge/Documents/Jorge/codes/personal-finance/frontend && npm test`.
- Nunca ler nem imprimir o `.env` da raiz. Para subir o compose, usar `--env-file` com um arquivo descartável fora do repositório e `-p` com um nome de projeto próprio (ex.: `pf-audit`). Nunca tocar no contêiner `personal-finance-postgres-1` nem no volume `personal-finance_postgres-data`.
- O repositório é público: nada de segredos, dados reais ou e-mails pessoais.
- Mensagens ao usuário com texto fixo (usar exatamente):
  - `STALE_VERSION`: "Este registro foi alterado em outra aba ou dispositivo. Carregue a versão atual e refaça a alteração."
  - Falha de bloqueio ou concorrência: "Os dados mudaram enquanto você salvava. Tente de novo."
  - Versão ausente: "Recarregue a página e tente de novo."
  - Erro de banco sem tratamento: "Ocorreu um erro inesperado. Tente de novo."
  - Login bloqueado: "Muitas tentativas de entrar com este e-mail. Aguarde alguns minutos e tente de novo."
  - Limite de cadastro: "Muitos cadastros feitos desta rede. Tente de novo mais tarde."
  - Limite do nginx: "Muitas requisições. Aguarde um pouco e tente de novo."
  - Senha só com espaços: "A senha não pode ter só espaços."
  - Senha igual ao e-mail: "A senha não pode ser igual ao e-mail."
  - Escrita sem resposta: "Não foi possível confirmar se a alteração foi salva. Confira a lista antes de tentar de novo."
  - Botão de recarga: "Carregar a versão atual".

## Review Focus

1. Um formulário aberto antes de uma liquidação, um pulo ou uma reativação do mesmo lançamento continua salvando, porque essas ações não mudam a versão. O teste fica na Task 4.
2. Editar uma regra muda a versão das ocorrências que ela atualiza, então um formulário de ocorrência aberto antes recebe 409 `STALE_VERSION`. O teste fica na Task 5.
3. Num 409 `STALE_VERSION`, o formulário mantém o que foi digitado até a pessoa pedir "Carregar a versão atual". Só então ele mostra os dados novos e salva com a versão nova. O teste fica na Task 6.
4. Falhas de login de um e-mail não bloqueiam outro e-mail, e o bloqueio acaba depois do prazo. O teste fica na Task 12.
5. Uma sessão que passou do tempo máximo responde 401 mesmo com uso contínuo, e um novo login funciona. O teste fica na Task 13.

---

## Lote 1: robustez do backend

### Task 1: Falhas de concorrência respondem 409 e bloqueios têm prazo (A-1)

**Files:**
- Create: `backend/src/main/java/com/personalfinance/shared/exception/ConcurrentChangeException.java`
- Modify: `backend/src/main/java/com/personalfinance/shared/exception/ApiExceptionHandler.java`
- Modify: `backend/src/main/java/com/personalfinance/card/repository/InvoiceRepository.java` (linha 68)
- Modify: `backend/src/main/java/com/personalfinance/card/service/PurchaseService.java` (linha 168)
- Modify: `backend/src/main/resources/application.yaml`
- Test: `backend/src/test/java/com/personalfinance/shared/exception/ConcurrencyFailureIT.java`

**Interfaces:**
- Produces:
  - `public class ConcurrentChangeException extends ConflictException`, com construtor sem argumentos e a mensagem fixa "Os dados mudaram enquanto você salvava. Tente de novo.";
  - o handler mapeia `org.springframework.dao.PessimisticLockingFailureException` e `org.springframework.orm.ObjectOptimisticLockingFailureException` para a mesma resposta 409 com essa mensagem;
  - a propriedade `app.database.lock-timeout` (padrão `10s`).

- [ ] **Step 1: Escrever o teste que falha.** `ConcurrencyFailureIT` usa `@SpringBootTest(webEnvironment = RANDOM_PORT, properties = "app.database.lock-timeout=500ms")`, com `TestcontainersConfiguration`.
  - Teste `editWaitingTooLongForALockAnswers409`: criar um lançamento; manter um `RowLock` em `transactions` nessa linha sem liberar; `PUT /api/transactions/{id}` com um corpo válido. Esperado: status 409 e `detail` igual a "Os dados mudaram enquanto você salvava. Tente de novo.".
- [ ] **Step 2: Rodar e ver falhar.** Comando: `./mvnw verify -Dit.test=ConcurrencyFailureIT -Dtest=NoSuchTest -Dsurefire.failIfNoSpecifiedTests=false`. Esperado: o PUT espera o bloqueio indefinidamente e o teste falha por timeout, ou responde 500.
- [ ] **Step 3: Implementar.**
  - Em `application.yaml`, adicionar `spring.datasource.hikari.connection-init-sql: "SET lock_timeout = '${app.database.lock-timeout}'"` e `app.database.lock-timeout: 10s`. Com isso, o PostgreSQL desiste da espera com SQLState 55P03, e o Spring traduz para `CannotAcquireLockException`, uma `PessimisticLockingFailureException`.
  - Criar `ConcurrentChangeException`.
  - Em `ApiExceptionHandler`, adicionar `@ExceptionHandler({PessimisticLockingFailureException.class, ObjectOptimisticLockingFailureException.class})` com a mesma resposta de `ConflictException`.
  - Trocar as duas `IllegalStateException` (`keep disappearing` e `close too early`) por `throw new ConcurrentChangeException()`. As duas só ocorrem quando faturas somem ou mudam durante tentativas repetidas.
- [ ] **Step 4: Rodar `ConcurrencyFailureIT` e depois `./mvnw verify`.** Esperado: tudo passa. Os testes de concorrência existentes esperam bloqueios por bem menos de 10 s.
- [ ] **Step 5: Commit.** `fix(backend): answer lock failures with 409 and bound lock waits`.

### Task 2: Erros de banco não gravam valores no log (B-11)

**Files:**
- Create: `backend/src/main/java/com/personalfinance/shared/database/DatabaseErrors.java`
- Modify: `backend/src/main/java/com/personalfinance/shared/exception/ApiExceptionHandler.java`
- Modify: `backend/src/main/java/com/personalfinance/recurrence/service/OccurrenceJob.java` (linhas 37-39)
- Test: `backend/src/test/java/com/personalfinance/shared/database/DatabaseErrorsTest.java`

**Interfaces:**
- Produces: `public static String describe(Throwable error)` em `DatabaseErrors`.
  - O resultado tem a classe da exceção mais externa, o SQLState e o nome da restrição, quando há uma `org.postgresql.util.PSQLException` na cadeia de causas.
  - Formato: `"<ClasseExterna> sqlState=<estado> constraint=<nome>"`. Cada parte só aparece se existir.
  - Nunca inclui `getMessage()` nem os detalhes do servidor.

- [ ] **Step 1: Escrever o teste que falha.** Em `DatabaseErrorsTest`, montar `new PSQLException(new ServerErrorMessage("SERROR\0C23514\0Mnew row violates check constraint\0nmy_check\0Dsecret row (Aluguel, 1800.00)\0"))`, embrulhada em `new DataIntegrityViolationException("x", psql)`.
  - Teste `describesStateAndConstraintWithoutTheMessage`: esperar exatamente `"DataIntegrityViolationException sqlState=23514 constraint=my_check"`, e que o resultado não contenha `Aluguel` nem `1800`.
  - Teste `describesOnlyTheClassWithoutADatabaseCause`: `describe(new IllegalStateException("secret"))` resulta em `"IllegalStateException"`.
- [ ] **Step 2: Rodar e ver falhar.** Comando: `./mvnw test -Dtest=DatabaseErrorsTest`.
- [ ] **Step 3: Implementar `describe`.** Percorrer a cadeia de causas até achar uma `PSQLException` e ler `getServerErrorMessage().getSQLState()` e `getConstraint()`.
  - Em `ApiExceptionHandler`, adicionar `@ExceptionHandler(DataAccessException.class)`. Ele registra `log.error("Database error: {}", DatabaseErrors.describe(e))`, sem passar a exceção ao logger, e responde 500 com `detail` "Ocorreu um erro inesperado. Tente de novo.".
  - O handler mais específico continua valendo para `PessimisticLockingFailureException` (Task 1). Conferir que os `catch (DataIntegrityViolationException)` dos serviços continuam tratando antes as violações conhecidas.
  - Em `OccurrenceJob`, trocar `e.getClass().getName()` por `DatabaseErrors.describe(e)`.
- [ ] **Step 4: Rodar o teste de unidade e `./mvnw verify`.**
- [ ] **Step 5: Commit.** `fix(backend): log database errors without row values`.

### Task 3: Edição de cartão e de categoria com transação e bloqueio (A-2)

**Files:**
- Modify: `backend/src/main/java/com/personalfinance/card/repository/CardRepository.java`
- Modify: `backend/src/main/java/com/personalfinance/card/service/CardService.java`
- Modify: `backend/src/main/java/com/personalfinance/category/repository/CategoryRepository.java`
- Modify: `backend/src/main/java/com/personalfinance/category/service/CategoryService.java`
- Test: `backend/src/test/java/com/personalfinance/card/CardConcurrencyIT.java`
- Test: `backend/src/test/java/com/personalfinance/category/CategoryConcurrencyIT.java`

**Interfaces:**
- Produces:
  - `Optional<CreditCard> findForUpdateByIdAndUserId(UUID id, UUID userId)` com `@Lock(PESSIMISTIC_WRITE)` em `CardRepository`;
  - `Optional<Category> findForUpdateByIdAndUserId(UUID id, UUID userId)`, igual, em `CategoryRepository`;
  - `CardService.update` e `CategoryService.update` passam a ser `@Transactional` e carregam com bloqueio. A Task 4 acrescenta a verificação de versão nesse ponto.

- [ ] **Step 1: Escrever os testes que falham.** Seguir o padrão de `TransactionConcurrencyIT.rowDeletedDuringADeleteAnswers404`.
  - `CardConcurrencyIT.cardDeletedDuringAnUpdateAnswers404`:
    1. abrir um `RowLock` em `credit_cards`;
    2. iniciar o `PUT /api/cards/{id}` em outra thread;
    3. `awaitWaiters(jdbcTemplate, "credit_cards", 1)`;
    4. `lock.execute("DELETE FROM credit_cards WHERE id = ?::uuid")` e `lock.commit()`.

    Esperado: 404 com a mensagem de cartão não encontrado.
  - `CardConcurrencyIT.updateWaitsForAnotherUpdate`: com o `RowLock`, `awaitWaiters` precisa ver 1 espera, o que prova que o PUT bloqueia a linha. Depois do `commit`, a resposta é 200.
  - O mesmo par em `CategoryConcurrencyIT`, com a tabela `categories`.
- [ ] **Step 2: Rodar e ver falhar.** Hoje o PUT não espera (`awaitWaiters` falha), e na corrida com a exclusão responde 500.
- [ ] **Step 3: Implementar.** Em `update`, trocar `get(...)` por `findForUpdateByIdAndUserId(...)` (404 se vazio), anotar `@Transactional` e manter o `save` com `saveAndFlush`. Anotar `create` com `@Transactional` também (B7).
- [ ] **Step 4: Rodar os dois ITs, `CardIT`, `CategoryIT` e depois `./mvnw verify`.**
- [ ] **Step 5: Commit.** `fix(backend): lock cards and categories while editing them`.

---

## Lote 2: versão nos registros (A-3)

A **versão** é a revisão do conteúdo editável de um registro.
- **Começo:** começa em 0.
- **O que incrementa:** os métodos do domínio que mudam o que um formulário edita.
- **O que não incrementa:** liquidar, desfazer a liquidação, pular e reativar sem mudar valores. Essas ações têm endpoints próprios e não sobrescrevem o formulário.
- **Verificação:** a requisição de edição leva a versão que o formulário carregou. O serviço compara essa versão com a atual depois de bloquear a linha, e responde 409 `STALE_VERSION` se forem diferentes.
- **Fora do escopo:** a exclusão não exige versão.
- **Por que não `@Version`:** não usar `@Version` do JPA, porque ele incrementaria a versão em qualquer mudança, inclusive na liquidação.

### Task 4: Versão em lançamentos, cartões e categorias

**Files:**
- Create: `backend/src/main/resources/db/migration/V7__add_versions.sql`
- Create: `backend/src/main/java/com/personalfinance/shared/exception/StaleVersionException.java`
- Modify: `shared/exception/ApiExceptionHandler.java` e `shared/validation/FieldMessages.java`
- Modify: entidades `Transaction`, `CreditCard` e `Category`; DTOs `TransactionResponse`, `UpdateTransactionRequest`, `CardResponse`, `UpdateCardRequest`, `CategoryResponse` e `UpdateCategoryRequest`; serviços `TransactionService`, `CardService` e `CategoryService`
- Modify: `backend/openapi.json`, `frontend/src/api/schema.d.ts`, os módulos de `frontend/src/api` e as telas que chamam `updateTransaction`, `updateCard` e `updateCategory`
- Modify: todos os ITs que enviam PUT para esses três recursos
- Test: `backend/src/test/java/com/personalfinance/transaction/TransactionVersionIT.java`, `card/CardVersionIT.java` e `category/CategoryVersionIT.java`

**Interfaces:**
- Produces:
  - **Coluna:** `version bigint NOT NULL DEFAULT 0` em `transactions`, `recurring_rules`, `card_purchases`, `credit_cards` e `categories`, todas na V7.
  - **Entidades:** `long getVersion()`. O incremento fica dentro de `Transaction.update`, `Transaction.followRule`, `CreditCard.update` e `Category.update`, só quando algum valor muda de fato.
  - **Respostas:** as respostas de lançamento, cartão e categoria ganham o campo `long version`.
  - **Requisições de edição:** ganham `@NotNull(message = FieldMessages.VERSION) Long version`, com `FieldMessages.VERSION` = "Recarregue a página e tente de novo.".
  - **`StaleVersionException extends ConflictException`:** tem a mensagem fixa de `STALE_VERSION` e o método `public static void check(long current, long sent)`, que lança a exceção quando os valores são diferentes.
  - **Handler:** responde 409 com a mesma mensagem e com a propriedade `code` = `"STALE_VERSION"` no `ProblemDetail`.
  - **Frontend:** `updateTransaction`, `updateCard` e `updateCategory` enviam a versão do registro que a tela carregou (por exemplo, `transaction.version`). A experiência de conflito fica para a Task 6.

- [ ] **Step 1: Escrever os testes que falham.**
  - `TransactionVersionIT`:
    - `editWithTheCurrentVersionSavesAndIncrementsIt`: criar o lançamento (resposta com `version` 0), fazer o PUT com `version` 0 e mudar o valor. Esperado: 200 com `version` 1.
    - `editWithAnOldVersionAnswersStaleVersion`: duas edições com `version` 0. A segunda recebe 409, `code` `STALE_VERSION` e a mensagem fixa, e o valor salvo continua o da primeira.
    - `editWithoutVersionAnswers400`: o corpo sem `version` dá 400 com `errors.version` = "Recarregue a página e tente de novo.".
    - `settlingKeepsTheVersionSoAnOpenFormStillSaves`: criar o lançamento, liquidar e desfazer a liquidação; depois, o PUT com `version` 0 responde 200. Esse teste cobre o item 1 do Review Focus.
    - `savingTheSameValuesKeepsTheVersion`: um PUT com os mesmos valores mantém `version` 0.
  - `CardVersionIT` e `CategoryVersionIT`: os casos equivalentes de versão atual, versão antiga e ausência de versão. Para categoria, incluir `archivingWithAnOldVersionAnswersStaleVersion`.
- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.**
  - Criar a migração V7.
  - Mapear o campo nas cinco entidades. `CardPurchase` e `RecurringRule` só precisam do campo; a Task 5 usa.
  - Fazer o incremento nos métodos de domínio listados e o `StaleVersionException.check(entity.getVersion(), request.version())` logo depois do bloqueio, nos três serviços.
  - Atualizar os ITs existentes que fazem PUT, enviando a versão atual (0 para um registro recém-criado, ou a lida da resposta).
  - Regenerar o contrato e os tipos, e ajustar as chamadas do frontend para enviar a versão.
- [ ] **Step 4: Verificar.** Rodar `./mvnw verify`; no frontend, `npm run lint`, `npm test` e `npm run build`.
- [ ] **Step 5: Commit.** `feat: detect concurrent edits of transactions, cards and categories`.

### Task 5: Versão em compras e regras

**Files:**
- Create: `backend/src/main/java/com/personalfinance/card/dto/UpdatePurchaseRequest.java` e `backend/src/main/java/com/personalfinance/recurrence/dto/UpdateRecurringRuleRequest.java`
- Modify: entidades `CardPurchase` e `RecurringRule`; `PurchaseResponse` e `RecurringRuleResponse`; `PurchaseController.update` e `RecurringRuleController.update`; `PurchaseService.update` e `RecurringRuleService.update`
- Modify: contrato, tipos e módulos `frontend/src/api/purchases.ts` e `recurringRules.ts`, mais as telas de edição
- Modify: os ITs que fazem PUT de compras e regras
- Test: `backend/src/test/java/com/personalfinance/card/PurchaseVersionIT.java` e `recurrence/RecurringRuleVersionIT.java`

**Interfaces:**
- Consumes: `StaleVersionException.check`, `FieldMessages.VERSION` e a coluna `version` (Task 4).
- Produces:
  - `UpdatePurchaseRequest` tem os mesmos campos e validações de `PurchaseRequest`, mais `version`;
  - `UpdateRecurringRuleRequest` faz o mesmo em relação a `RecurringRuleRequest`;
  - as requisições de criação não mudam;
  - as respostas ganham `long version`;
  - `CardPurchase.update` e `RecurringRule.update` incrementam a versão quando algo muda.

- [ ] **Step 1: Escrever os testes que falham.**
  - `PurchaseVersionIT`: versão atual, versão antiga (409 `STALE_VERSION` e as parcelas inalteradas) e ausência de versão (400).
  - `RecurringRuleVersionIT`:
    - os mesmos três casos;
    - `editingTheRuleChangesTheVersionOfTheOccurrencesItUpdates`: criar a regra, ler a versão (0) de uma ocorrência pendente e editar o valor da regra. A ocorrência vem com `version` 1, e um PUT dela com `version` 0 dá 409 `STALE_VERSION`. Esse teste cobre o item 2 do Review Focus.
    - `editingTheRuleWithAnOldVersionLeavesTheOccurrencesAlone`: com a versão antiga, a regra e as ocorrências mantêm os valores.
- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.** Fazer a verificação depois do bloqueio da compra ou da regra, antes de qualquer outra escrita. Regenerar o contrato e os tipos, ajustar o frontend para enviar a versão e atualizar os ITs.
- [ ] **Step 4: Verificar.** Rodar `./mvnw verify`, e no frontend `npm run lint`, `npm test` e `npm run build`.
- [ ] **Step 5: Commit.** `feat: detect concurrent edits of purchases and recurring rules`.

### Task 6: Frontend trata o conflito de versão (W2)

**Files:**
- Modify: `frontend/src/api/client.ts`, onde `ApiError` ganha `code?: string`, lido de `problem.code`, e entra `isStaleVersion(error): boolean`
- Create: `frontend/src/components/StaleVersionNotice.tsx`
- Modify: `TransactionFormPage.tsx`, `RecurringRuleFormPage.tsx`, `CardFormPage.tsx`, `PurchaseFormPage.tsx`, `CategoriesPage.tsx`, `CategoryForm.tsx` e os hooks `useTransactions`, `useRecurringRules`, `useCards`, `usePurchases` e `useCategories`
- Test: `StaleVersionNotice.test.tsx` e os testes dos quatro formulários e de categorias

**Interfaces:**
- Consumes: o 409 com `code` `STALE_VERSION` (Tasks 4 e 5).
- Produces:
  - **`isStaleVersion(error)`:** verdadeiro para `ApiError` com status 409 e `code === 'STALE_VERSION'`.
  - **`StaleVersionNotice({ message, onReload })`:** mostra a mensagem em `role="alert"` e o botão "Carregar a versão atual".
  - **Hooks de mutação:** invalidam os dados também em `isStaleVersion`, como já fazem no 404.
  - **Páginas de edição:** a página guarda um contador de recargas. A `key` do formulário passa a ser `${data.id}-${reloads}`, e o `onReload` faz `await refetch()` e depois incrementa o contador. A `key` não inclui a versão, para uma atualização em segundo plano nunca remontar o formulário sozinha.

- [ ] **Step 1: Escrever os testes que falham.** Para cada formulário de edição:
  - `keepsWhatWasTypedOnAStaleVersion`: o PUT responde 409 `STALE_VERSION`. Esperado: o alerta com a mensagem fixa e o botão aparecem, e os campos mantêm o que foi digitado.
  - `reloadsTheCurrentVersionOnRequest`: depois do conflito, clicar em "Carregar a versão atual" faz o GET retornar a versão 1 com outro valor. Esperado: os campos mostram o valor novo, e o próximo PUT envia `version: 1`. Esse teste cobre o item 3 do Review Focus.

  Em categorias, `archiveWithAStaleVersionShowsTheMessageAndRefreshes`: o arquivamento com 409 mostra a mensagem e invalida `['categories']`.
- [ ] **Step 2: Rodar e ver falhar** (pelo comando do Vitest das Global Constraints).
- [ ] **Step 3: Implementar.** No lugar do erro geral, o formulário mostra o `StaleVersionNotice` quando `isStaleVersion(save.error)`.
- [ ] **Step 4: Verificar.** Rodar `npm run lint`, `npm test` e `npm run build`.
- [ ] **Step 5: Commit.** `feat(frontend): let the user reload a record that changed elsewhere`.

---

## Lote 3: consultas e índices

### Task 7: Evolução, login e índices (A-4, A-5, B-9)

**Files:**
- Create: `backend/src/main/resources/db/migration/V8__add_query_indexes.sql`
- Modify: `backend/src/main/java/com/personalfinance/dashboard/repository/DashboardRepository.java` (`evolution`)
- Modify: `backend/src/main/java/com/personalfinance/user/repository/UserRepository.java`
- Modify: `backend/src/main/resources/application.yaml`
- Test: `backend/src/test/java/com/personalfinance/dashboard/EvolutionIT.java` e `backend/src/test/java/com/personalfinance/QueryIndexesIT.java`

**Interfaces:**
- Produces:
  - Índices na V8:
    - `invoices_user_due_on_idx ON invoices (user_id, due_on)`;
    - `invoices_user_due_month_idx ON invoices (user_id, due_month)`;
    - `transactions_user_pending_due_on_idx ON transactions (user_id, due_on) WHERE status = 'PENDING'`.
  - `UserRepository.findByEmail` passa a ter `@Query("SELECT u FROM User u WHERE lower(u.email) = :email")`, mantendo assinatura e comportamento (o e-mail já chega normalizado).

- [ ] **Step 1: Escrever os testes que falham.**
  - `EvolutionIT.entriesOutsideTheTwelveMonthsAreIgnored`: lançamentos e parcelas dois anos antes e dois anos depois não mudam nenhum mês. Se `EvolutionIT` já cobre esse caso, registrar isso e seguir sem o teste novo.
  - `QueryIndexesIT.indexesForUserQueriesExist`: consulta `pg_indexes` e espera os três nomes.
- [ ] **Step 2: Rodar e ver falhar.** Só o `QueryIndexesIT` deve falhar. A evolução já dá o resultado certo, e a mudança é de custo.
- [ ] **Step 3: Implementar.**
  - Em `evolution`, trocar `LEFT JOIN (ENTRIES) e` por `LEFT JOIN (SELECT * FROM (ENTRIES) a WHERE a.due_on >= :first AND a.due_on < :end) e`, com o parâmetro `end = last.plusMonths(1)`.
  - Criar a V8.
  - Anotar `findByEmail` com a `@Query`.
  - Em `application.yaml`, adicionar `spring.jpa.properties.hibernate.jdbc.batch_size: 50`, `hibernate.order_inserts: true` e `hibernate.order_updates: true`.
- [ ] **Step 4: Verificar.** Rodar `./mvnw verify`. Em seguida, com a aplicação de teste ou o compose descartável, rodar `EXPLAIN` da consulta de evolução e anotar no relatório da task se aparece `Index Scan` em `transactions_user_due_on_idx`. É uma observação, não um critério de aprovação.
- [ ] **Step 5: Commit.** `perf(backend): bound the evolution query and add indexes for user queries`.

---

## Lote 4: frontend

### Task 8: Gráfico sob demanda e hooks fora das props (A-10, B-6)

**Files:**
- Modify: `frontend/src/features/home/HomePage.tsx`, `Agenda.tsx`, `MonthSummary.tsx` e `EvolutionChart.tsx`
- Test: os testes existentes de `HomePage`/`EvolutionChart`, mais um teste novo da falha ao carregar o chunk

**Interfaces:**
- Produces:
  - `EvolutionChart` passa a ser importado com `React.lazy`, dentro de `<Suspense>` com um espaço reservado de 240 px de altura;
  - um error boundary local mostra "Não foi possível carregar o gráfico." e o botão "Tentar novamente", que remonta o componente;
  - os hooks chamados em props (`query={useEvolution(month)}` e semelhantes) viram constantes no topo do componente.

- [ ] **Step 1: Escrever o teste que falha.** `chartLoadFailureKeepsTheRestOfTheHomePage`: com o módulo do gráfico simulado para rejeitar o carregamento, o resumo e a agenda continuam na tela e o alerta do gráfico aparece. Os testes existentes do gráfico passam a usar `findBy…`.
- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.**
- [ ] **Step 4: Verificar.** Rodar `npm run lint`, `npm test` e `npm run build`. A saída do build precisa mostrar o chunk inicial abaixo de 500 kB e um chunk separado para o gráfico. Anotar os tamanhos no relatório da task.
- [ ] **Step 5: Commit.** `perf(frontend): load the evolution chart on demand`.

### Task 9: Telas resistentes a falhas de atualização (A-11, B-3, B-5)

**Files:**
- Modify: `frontend/src/features/categories/CategoryChoice.tsx`, `TransactionFormPage.tsx`, `RecurringRuleFormPage.tsx`, `PurchaseFormPage.tsx`, `CardPage.tsx`, `MonthInvoices.tsx` e `queryClient.ts`, além das consultas que repetem `retry: false`
- Test: os testes desses componentes

**Interfaces:**
- Produces:
  - **Categorias:** o `CategoryChoice` e os botões "Salvar" decidem pela presença de `categories.data`. O erro só aparece quando não há dados.
  - **Falhas de atualização:** `CardPage` (cartão e faturas) e `MonthInvoices` mostram `RefreshError` quando `isRefetchError`, como `CardsPage`.
  - **Retry:** o `queryClient` passa a ter `retry: false` como padrão, e as repetições de `retry: false` nas consultas são removidas. O comentário "The screens offer their own Tentar novamente" vai para o `queryClient`.

- [ ] **Step 1: Escrever os testes que falham.**
  - `keepsTheFormUsableWhenACategoryRefreshFails`, nos três formulários: com o cache de categorias preenchido, uma atualização de categorias que falha mantém o select e o botão "Salvar" habilitado.
  - `showsWhenRefreshingTheCardFails` e `showsWhenRefreshingMonthInvoicesFails`.
- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.**
- [ ] **Step 4: Verificar.** Rodar `npm run lint`, `npm test` e `npm run build`.
- [ ] **Step 5: Commit.** `fix(frontend): keep screens usable when a background refresh fails`.

### Task 10: Escrita sem resposta não convida a duplicar (A-12)

**Files:**
- Modify: `frontend/src/api/client.ts` e `frontend/src/api/errorMessage.ts`, mais os hooks de mutação que invalidam dados no erro
- Test: `frontend/src/api/client.test.ts`, `errorMessage.test.ts` e o teste de um formulário

**Interfaces:**
- Produces:
  - `export class UncertainWriteError extends Error`: o `apiFetch` lança essa exceção quando um método não seguro (POST, PUT ou DELETE) termina em timeout ou erro de rede, sem resposta HTTP;
  - `errorMessage` devolve, para ela, "Não foi possível confirmar se a alteração foi salva. Confira a lista antes de tentar de novo.";
  - os hooks de mutação invalidam os dados também nesse erro;
  - um GET com timeout continua com o erro atual.

- [ ] **Step 1: Escrever os testes que falham.**
  - `writeWithoutResponseIsUncertain`: `fetch` rejeita com `TypeError` num POST, e o `apiFetch` lança `UncertainWriteError`.
  - `readWithoutResponseIsNotUncertain`: no GET, o erro continua o atual.
  - A mensagem de `errorMessage`.
  - Num formulário de lançamento, o erro de rede mostra a mensagem e invalida `['transactions']`.
- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.**
- [ ] **Step 4: Verificar.** Rodar `npm run lint`, `npm test` e `npm run build`.
- [ ] **Step 5: Commit.** `fix(frontend): warn that a write without response may have been saved`.

---

## Lote 5: proteções para publicar a aplicação (A-6 a A-9)

Valores padrão, configuráveis por variável de ambiente:

| Item | Valor |
|---|---|
| Sessão inativa | 2 h (`SESSION_IDLE_TIMEOUT`) |
| Duração máxima da sessão | 12 h (`SESSION_MAX_AGE`) |
| Sessões por usuário | 5 |
| Falhas de login por e-mail | 5 em 15 min, depois bloqueio de 15 min |
| Cadastros por IP | 10 por hora |

Os testes de integração cadastram muitos usuários a partir de 127.0.0.1. Por isso, `pom.xml` (surefire e failsafe) define `app.auth.registrations-per-hour=1000000`, e só o IT do limite usa um valor baixo.

### Task 11: Limites de login e de cadastro, e regras de senha (A-6, S7)

**Files:**
- Create: `backend/src/main/java/com/personalfinance/auth/security/AuthLimits.java`, `AttemptLimiter.java` e `LoginThrottleFilter.java`
- Modify: `SecurityConfig.java`, `AuthController.java` (ou `RegistrationService`), `RegisterRequest.java`, `application.yaml` e `backend/pom.xml` (propriedade de teste)
- Modify: `frontend/src/features/auth/LoginPage.tsx` e `RegisterPage.tsx`, só se o 429 não mostrar o `detail`
- Test: `backend/src/test/java/com/personalfinance/auth/security/AttemptLimiterTest.java`, `auth/LoginThrottleIT.java`, `auth/RegistrationLimitIT.java` e `auth/dto/RegisterRequestTest.java`; os testes de `LoginPage` e `RegisterPage`

**Interfaces:**
- Produces:
  - **`AuthLimits`:** `@ConfigurationProperties(prefix = "app.auth") record AuthLimits(int loginFailures, Duration loginWindow, Duration loginLockout, int registrationsPerHour)`, com padrões 5, 15m, 15m e 10.
  - **`AttemptLimiter(int max, Duration window, Duration lockout, Clock clock)`:**
    - `boolean isBlocked(String key)`;
    - `void recordFailure(String key)`;
    - `void reset(String key)`;
    - é seguro entre threads (`ConcurrentHashMap`), remove as entradas expiradas a cada acesso e guarda no máximo 10.000 chaves, descartando as mais antigas.
  - **Login:** o filtro roda antes da autenticação em `POST /api/auth/login` e usa como chave o e-mail normalizado (`Emails`). Se o e-mail estiver bloqueado, responde 429 com `ProblemDetail` (`application/problem+json`) e a mensagem fixa de login bloqueado. A falha de credencial (`BadCredentialsException`) chama `recordFailure`, e o sucesso chama `reset`. Erros internos não contam, porque o `AuthenticationEntryPointFailureHandler` atual os relança.
  - **Cadastro:** `POST /api/auth/register` conta por `request.getRemoteAddr()`. Ao passar de `registrationsPerHour`, responde 429 com a mensagem fixa de cadastro.
  - **`RegisterRequest`:** recusa a senha só com espaços ("A senha não pode ter só espaços.") e a senha igual ao e-mail, sem diferenciar maiúsculas ("A senha não pode ser igual ao e-mail."), ambas no campo `password`.

- [ ] **Step 1: Escrever os testes que falham.**
  - `AttemptLimiterTest`, com `MutableClock`:
    - `blocksAfterTheMaximumWithinTheWindow`;
    - `unblocksAfterTheLockout`;
    - `failuresOutsideTheWindowDoNotAdd`;
    - `resetClearsTheKey`;
    - `keysAreIndependent`.
  - `LoginThrottleIT`:
    - `fiveWrongPasswordsBlockTheEmail`: o sexto login, mesmo com a senha certa, responde 429 com a mensagem fixa;
    - `anotherEmailIsNotBlocked` (item 4 do Review Focus);
    - `successResetsTheFailures`: 4 falhas, um sucesso e mais 4 falhas não bloqueiam;
    - `blockedEmailLogsInAfterTheLockout`, com `MutableClock` (item 4 do Review Focus).
  - `RegistrationLimitIT`, com `app.auth.registrations-per-hour=2`: o terceiro cadastro do mesmo IP responde 429 com a mensagem fixa.
  - `RegisterRequestTest`: senha só com espaços e senha igual ao e-mail.
  - No frontend, `showsTheMessageWhenLoginIsThrottled`: um 429 com `detail` mostra o `detail`.
- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.** O filtro escreve o `ProblemDetail` pelo `ObjectMapper` do contexto. Registrar `AuthLimits` com `@EnableConfigurationProperties` ou `@ConfigurationPropertiesScan`. Usar o `Clock` da aplicação.
- [ ] **Step 4: Verificar.** Rodar `./mvnw verify`, e no frontend `npm run lint`, `npm test` e `npm run build`.
- [ ] **Step 5: Commit.** `feat(auth): limit login failures and registrations, refuse trivial passwords`.

### Task 12: Sessão com prazo, limite por usuário e cookies seguros atrás de HTTPS (A-7, A-8)

**Files:**
- Create: `backend/src/main/java/com/personalfinance/auth/security/SessionLimits.java` e `SessionMaxAgeFilter.java`
- Modify: `SecurityConfig.java`, `application.yaml` e `.env.example`
- Modify: `backend/src/test/java/com/personalfinance/ApiClient.java`, que ganha um método para enviar cabeçalhos extras
- Test: `backend/src/test/java/com/personalfinance/auth/SessionLimitsIT.java` e `auth/SecureCookiesIT.java`

**Interfaces:**
- Produces:
  - **`SessionLimits`:** `@ConfigurationProperties(prefix = "app.session") record SessionLimits(Duration maxAge, int maxPerUser)`, com padrões `${SESSION_MAX_AGE:12h}` e 5.
  - **Sessão inativa:** `server.servlet.session.timeout: ${SESSION_IDLE_TIMEOUT:2h}`.
  - **Atributo de login:** no login bem-sucedido, a sessão recebe o atributo `auth.loggedInAt` (`Instant` do `Clock`).
  - **Prazo máximo:** o `SessionMaxAgeFilter` invalida a sessão e responde 401 quando o `Clock` passa de `loggedInAt + maxAge`.
  - **Sessões por usuário:** `sessionManagement(s -> s.maximumSessions(maxPerUser).expiredSessionStrategy(...))`, respondendo 401 à sessão expirada, com `HttpSessionEventPublisher` e `SessionRegistry`. `AuthenticatedUser` precisa ter `equals` e `hashCode` pelo id do usuário, para o registro contar as sessões do mesmo usuário.
  - **Proxy:** `server.forward-headers-strategy: native`.

- [ ] **Step 1: Escrever os testes que falham.**
  - `SessionLimitsIT`, com `MutableClock`:
    - `sessionEndsAfterTheMaximumAgeEvenWhenUsed` (item 5 do Review Focus): o login acontece; o relógio avança 11 h, e `/api/auth/me` responde 200; avança mais 2 h, e responde 401; um novo login funciona.
    - `sixthLoginExpiresTheOldestSession`: seis clientes entram com o mesmo usuário, e o primeiro recebe 401 na requisição seguinte.
  - `SecureCookiesIT`:
    - `cookiesAreSecureAndHstsIsSentBehindHttps`: o login com `X-Forwarded-Proto: https` traz `Secure` no `Set-Cookie` de `JSESSIONID` e no de `XSRF-TOKEN`, e a resposta traz `Strict-Transport-Security`;
    - `plainHttpKeepsWorkingLocally`: sem o cabeçalho, nenhum dos dois cookies tem `Secure` e não há HSTS.
- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.** Documentar no `.env.example` `SESSION_IDLE_TIMEOUT` e `SESSION_MAX_AGE`, comentados, com os padrões.
- [ ] **Step 4: Verificar.** Rodar `./mvnw verify`, incluindo `SessionIT` e `LoginOutageIT`.
- [ ] **Step 5: Commit.** `feat(auth): bound session lifetime and count, mark cookies secure behind https`.

### Task 13: nginx como borda segura (A-6, A-7, A-9)

**Files:**
- Create: `frontend/security-headers.conf`
- Modify: `frontend/nginx.conf` e `frontend/Dockerfile` (copiar o arquivo novo)
- Test: e2e (`e2e/acceptance.spec.ts`) e checagens com `curl`

**Interfaces:**
- Produces:
  - **Servidor:** `server_tokens off;`.
  - **Cabeçalhos de segurança**, com `always`, em `security-headers.conf`, incluído no `server` e em cada `location` que tenha `add_header` próprio:
    - `Content-Security-Policy "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'"`;
    - `X-Content-Type-Options nosniff`;
    - `X-Frame-Options DENY`;
    - `Referrer-Policy same-origin`.
  - **HSTS:** `Strict-Transport-Security $hsts always`. O `$hsts` sai de um `map` e vale `"max-age=31536000; includeSubDomains"` quando o proto encaminhado é `https`, e vazio caso contrário. Com o valor vazio, o nginx não envia o cabeçalho.
  - **Cabeçalhos para a API:** `X-Forwarded-For $remote_addr`, substituindo o valor do cliente. `X-Forwarded-Proto $forwarded_proto`, vindo de `map $http_x_forwarded_proto $forwarded_proto { default $scheme; https https; }`. Um comentário explica que, atrás de outro proxy, é preciso configurar `set_real_ip_from` e `real_ip_header`.
  - **Limite de requisições:** `limit_req_zone $binary_remote_addr zone=auth:10m rate=30r/m;` com `limit_req zone=auth burst=20 nodelay;` em `location ~ ^/api/auth/(login|register)$`, `limit_req_status 429`, e `error_page 429` apontando para um `location` interno. Esse `location` devolve `application/problem+json` com `{"status":429,"detail":"Muitas requisições. Aguarde um pouco e tente de novo."}`.
  - **Actuator:** `location /actuator/` vira `location = /actuator/health`.

- [ ] **Step 1: Escrever o teste que falha.** No e2e, `test('security headers')`: a resposta de `/` tem `content-security-policy` com `frame-ancestors 'none'`, `x-content-type-options: nosniff`, e não tem `server` com a versão. `GET /actuator/info` responde o `index.html` do SPA (fallback), e não um JSON do actuator.
- [ ] **Step 2: Rodar e ver falhar.** Subir o compose descartável e rodar o e2e, conforme as Global Constraints e o README do e2e.
- [ ] **Step 3: Implementar.** Validar a sintaxe com `docker compose -p pf-audit ... exec web nginx -t`, ou com o build da imagem.
- [ ] **Step 4: Verificar.**
  - O e2e completo passa, o que confirma que a CSP não quebra o app nem o gráfico.
  - O `curl` de 60 POSTs seguidos em `/api/auth/login` recebe 429 com o JSON.
  - Uma requisição com `X-Forwarded-Proto: https` recebe `Strict-Transport-Security`, e uma sem esse cabeçalho não recebe.
  - Anotar os resultados no relatório da task.
  - Derrubar o compose descartável com `down -v`.
- [ ] **Step 5: Commit.** `feat(frontend): harden nginx with security headers and rate limits`.

---

## Lote 6: operação e documentação

### Task 14: ADRs, README, backup e Dependabot (A-14, parte de A-15)

**Files:**
- Create: `docs/adr/0009-record-versions.md` e `docs/adr/0010-public-exposure-protections.md`
- Modify: `README.md`, `.gitignore`, `.github/dependabot.yml` e `docs/adr/0002-session-authentication.md` (uma linha de referência ao 0010)

**Interfaces:**
- Produces:
  - **ADR 0009:** a versão do conteúdo editável, quais ações a mudam e quais não, e por que não `@Version`.
  - **ADR 0010:**
    - os limites e prazos da sessão, com os valores padrão;
    - a confiança nos cabeçalhos encaminhados, e o que configurar atrás de outro proxy;
    - os limites em memória (valem para uma instância);
    - o que ainda falta antes de abrir o cadastro na nuvem: recuperação de senha por e-mail (já na spec) e verificação de e-mail.
  - **README:**
    - seção "Backup e restauração" com `docker compose exec postgres pg_dump -Fc -U <usuário> <banco> > backup.dump` e o `pg_restore` correspondente, o aviso de que `docker compose down -v` apaga os dados, e um lembrete de fazer backup antes de trocar a major do PostgreSQL;
    - as variáveis novas (`SESSION_IDLE_TIMEOUT`, `SESSION_MAX_AGE`);
    - uma nota de que a sessão agora expira.
  - **`.gitignore`:** `*.dump`, `*.sql.gz`.
  - **Dependabot:** entrada `package-ecosystem: docker-compose` em `/`, ignorando majors, como as entradas de Docker.

- [ ] **Step 1:** Escrever os ADRs e as mudanças de README, `.gitignore` e Dependabot.
- [ ] **Step 2:** Conferir que cada comando do README funciona contra o compose descartável (`pg_dump` e `pg_restore` num banco de teste) e anotar o resultado no relatório.
- [ ] **Step 3: Commit.** `docs: record versions and exposure protections, document backups`.

---

## Lote 7: limpeza

### Task 15: Duplicação e código morto no backend (B-12, B-13, B-14)

**Files:**
- Modify: `shared/validation/SupportedDates.java` (novo `require(YearMonth)`) e os três controllers que repetem a validação (`InvoiceController`, `DashboardController` e `TransactionController`)
- Create: `shared/text/PortugueseOrder.java`, que expõe `public static Comparator<String> ignoringCase()`
- Modify: `CardService`, `CategoryService`, `RecurringRuleService` e `InvoiceService`, que passam a usar `PortugueseOrder`
- Modify: remover os campos e métodos sem uso listados em B10 (`audit-3-backend-quality.md`). Manter `Transaction.createdAt`, que é usado. `CreditCardTest` passa a testar `InvoiceDates` no lugar de `CreditCard.closingOn` e `CreditCard.dueOnAfterClosing`, que são removidos.
- Modify: `CategoryService`, cujas mensagens `NOT_FOUND` e `DUPLICATE` vão para `CategoryMessages`
- Test: os testes existentes e um `SupportedDatesTest.requireRefusesMonthsOutsideTheRange`

- [ ] **Step 1:** Escrever `SupportedDatesTest`. Cobrir 1999-12 (recusado), 2000-01, 2100-12 e 2101-01 (recusado). A recusa lança `UnreadableRequestException`.
- [ ] **Step 2:** Rodar e ver falhar.
- [ ] **Step 3:** Fazer as mudanças sem alterar o comportamento. Não criar a anotação composta `@Money`: ela poderia mudar `minimum`/`maximum` no `openapi.json`, e o ganho é pequeno.
- [ ] **Step 4:** Rodar `./mvnw verify`, inclusive o `OpenApiContractIT`, que deve passar sem regenerar o contrato.
- [ ] **Step 5: Commit.** `refactor(backend): remove duplication and unused code`.

### Task 16: Duplicação no frontend (W7, W8)

**Files:**
- Modify: `frontend/src/lib/dates.ts`, que exporta `pad` e `daysIn`, e `frontend/src/lib/invoicePreview.ts`, que passa a usá-los
- Create: `frontend/src/components/LoadError.tsx`, extraído de `PurchaseFormPage.tsx:228` e usado nos blocos equivalentes de "carregando / falhou / não encontrado"
- Modify: os links primários que copiam a string de classes (`CardsPage.tsx:76`, `RecurringRulesPage.tsx:79`, `TransactionsPage.tsx:53` e `CardPage.tsx:101`), que passam a usar `buttonVariants`
- Test: os testes existentes

- [ ] **Step 1:** Fazer as mudanças sem alterar o comportamento nem os textos.
- [ ] **Step 2:** Rodar `npm run lint`, `npm test` e `npm run build`.
- [ ] **Step 3: Commit.** `refactor(frontend): share date helpers, load errors and link styles`.

---

## Fora deste plano

Por decisão de escopo:
- **A-13**, limite na lista de atrasados: muda a tela.
- **B-1 e B-2:** são definições de produto.
- **B-7 e B-8:** são opcionais.
- **Parte de B-16:** imagens fixadas por digest, nginx sem root, `tsconfig` do e2e, Node com fonte única, JVM e cache do CI.
- **A-15 e A-16:** configurações do GitHub que o dono do repositório precisa fazer, como deixar o e2e obrigatório, ativar alertas e code scanning e esconder o e-mail.
