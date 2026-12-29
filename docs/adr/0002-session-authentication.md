# 2. Autenticação por sessão em cookie

**Situação:** aceita em 2026-12-17

## Contexto

O único cliente da API é o frontend web, servido na mesma origem. Um JWT guardado no navegador pode ser lido por scripts maliciosos e é difícil de revogar.

## Decisão

Usar Spring Security com sessão no servidor, cookie `HttpOnly` e proteção CSRF.

## Consequências

- O logout encerra a sessão imediatamente, e o JavaScript nunca lê a credencial.
- Frontend e API precisam ficar na mesma origem. Em desenvolvimento, o proxy do Vite cuida disso.
- Um app móvel futuro pode exigir outro mecanismo.
- As sessões ficam na memória da API: reiniciá-la encerra todas. Para rodar mais de uma instância, será preciso compartilhá-las.
- Os prazos e limites das sessões e do login estão na [decisão 10](0010-public-exposure-protections.md).
