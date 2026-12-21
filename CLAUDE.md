# Personal Finance

Controle financeiro pessoal. API Spring Boot em `backend/`, React em `frontend/`.

## Comandos

- Banco: `docker compose up -d --wait`
- Backend (em `backend/`): `./mvnw spring-boot:run`, `./mvnw verify` (exige Docker)
- Frontend (em `frontend/`): `npm run dev`, `npm run lint`, `npm test`, `npm run build`
- Contrato da API: após mudar controladores ou DTOs, `./mvnw verify -Dit.test=OpenApiContractIT -Dopenapi.update=true` (em `backend/`) e depois `npm run api:types` (em `frontend/`)

## Convenções

- Código, tabelas e commits em inglês; interface e documentação em português.
- Conventional Commits. Mudanças entram na `main` por pull request com CI verde.
- Pacotes do backend por funcionalidade, sob `com.personalfinance`, com as camadas dentro de cada uma (`controller`, `service`, `repository`, `model`, `dto`). Código comum em `shared`. Veja `docs/adr/0006-layers-inside-features.md`.
- Testes de integração do backend terminam em `IT`.
- Nunca altere uma migração Flyway já integrada; crie uma nova.
- O repositório é público: nada de segredos, dados financeiros reais ou e-mails pessoais.

## Regras financeiras

Leia `docs/superpowers/specs/2026-12-17-personal-finance-design.md` antes de mexer em valores, parcelas, faturas ou recorrência, e escreva o teste primeiro. Dinheiro é sempre `BigDecimal` e `NUMERIC(12,2)`.
