# 4. Isolamento dos dados por usuário

**Situação:** aceita em 2026-12-17

## Contexto

Vários usuários compartilham o mesmo banco. Um filtro esquecido em uma única consulta, ou um identificador aceito da requisição, expõe os dados financeiros de outra pessoa.

## Decisão

- Toda tabela com dados de um usuário tem `user_id NOT NULL` referenciando `users`.
- Toda consulta de repositório recebe o id do usuário.
- O id vem somente da sessão (`@AuthenticationPrincipal`), nunca do corpo, do caminho ou dos parâmetros da requisição.
- O recurso de outro usuário responde 404, como se não existisse, para não revelar que ele existe.
- Cada funcionalidade inclui um teste com dois usuários, provando que um não lê nem altera os dados do outro.

## Consequências

- Esquecer o filtro vira falha de teste, não vazamento em produção.
- Repositórios não oferecem busca apenas por id em tabelas com dono.
- Os testes de cada funcionalidade ficam um pouco maiores, pois precisam de dois usuários.
