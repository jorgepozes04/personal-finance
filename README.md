# Personal Finance

[![CI](https://github.com/jorgepozes04/personal-finance/actions/workflows/ci.yml/badge.svg)](https://github.com/jorgepozes04/personal-finance/actions/workflows/ci.yml)

Aplicação web de controle financeiro pessoal: entradas, saídas, despesas fixas, cartão de crédito com parcelas e dashboards.

**Situação:** em desenvolvimento. A fundação e o acesso estão prontos: API, banco, CI, cadastro, login e logout. As funcionalidades financeiras vêm nas próximas etapas.

## Tecnologias

- **Backend:** Java 21, Spring Boot 4, Spring Security, PostgreSQL, Flyway
- **Frontend:** React, TypeScript, Vite, React Router, TanStack Query, Tailwind CSS
- **Testes:** JUnit, Testcontainers, Vitest, Testing Library
- **Infraestrutura:** Docker Compose, GitHub Actions

## Como executar

Você precisa de Java 21, Node.js 26 e Docker em execução.

```bash
git clone https://github.com/jorgepozes04/personal-finance.git
cd personal-finance
docker compose up -d --wait
```

Em um terminal, inicie a API:

```bash
cd backend
./mvnw spring-boot:run
```

Em outro, inicie o frontend:

```bash
cd frontend
npm ci
npm run dev
```

Abra http://localhost:5173. Você verá a tela de login, com o aviso "Servidor online" e o link "Criar conta". Cadastre-se para entrar; a página inicial mostra uma saudação com o seu nome. As sessões ficam em memória, então reiniciar a API encerra o login.

No PowerShell, use `.\mvnw.cmd` no lugar de `./mvnw`. Se o PowerShell bloquear o `npm`, use `npm.cmd`.

Se a porta 5432 estiver ocupada, copie `.env.example` para `.env` e altere `POSTGRES_PORT`.

## Testes

Os testes do backend usam um PostgreSQL temporário, então o Docker precisa estar em execução.

```bash
cd backend
./mvnw verify
```

```bash
cd frontend
npm run lint
npm test
npm run build
```

## Estrutura

```
backend/    API Spring Boot e migrações do banco
frontend/   aplicação React
docs/       design do projeto, planos e decisões de arquitetura
```

## Roteiro

- [x] Etapa 0: fundação
- [x] Etapa 1: cadastro e login
- [ ] Etapa 2: categorias e lançamentos
- [ ] Etapa 3: lançamentos fixos
- [ ] Etapa 4: cartão de crédito e faturas
- [ ] Etapa 5: dashboard
- [ ] Etapa 6: versão 1.0

O detalhamento está no [design do projeto](docs/superpowers/specs/2026-12-17-personal-finance-design.md), nas [decisões de arquitetura](docs/adr) e nas [issues](https://github.com/jorgepozes04/personal-finance/issues).

## Licença

[MIT](LICENSE)
