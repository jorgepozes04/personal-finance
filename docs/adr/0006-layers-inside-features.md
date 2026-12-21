# 6. Camadas dentro de cada funcionalidade

**Situação:** aceita em 2026-12-21. Complementa a [decisão 1](0001-modular-monolith.md).

## Contexto

Cada funcionalidade do backend era um pacote único. Com `transaction` em 13 arquivos soltos, ficou difícil saber onde procurar cada coisa. Um MVC com as camadas na raiz (`controller`, `service`, `model`) resolveria isso, mas espalharia cada funcionalidade por várias pastas, e ainda faltam lançamentos fixos, cartão e dashboards.

## Decisão

O primeiro nível continua sendo a funcionalidade. Dentro dela, os arquivos ficam nas camadas do MVC:

| Pasta | O que contém |
|---|---|
| `controller` | rotas HTTP |
| `service` | regras de negócio e transações |
| `repository` | acesso ao banco |
| `model` | entidades, enums e regras do próprio valor |
| `dto` | o que entra e sai pela API |

A camada de visão do MVC é o frontend em React. Cada funcionalidade cria só as pastas de que precisa, e pode ter outras quando nenhuma destas serve, como `auth/security` e `transaction/validation`.

O código sem funcionalidade própria fica em `shared`: configuração, banco, erros e validações.

Os testes de integração ficam na raiz da funcionalidade, porque passam por todas as camadas. Um teste de unidade fica no mesmo pacote da classe testada.

## Consequências

- O nome da pasta diz o papel do arquivo, e a funcionalidade continua junta.
- Classes usadas por outra camada precisam ser `public`, então o compilador protege menos os detalhes internos.
- Há mais pastas, e algumas têm um único arquivo.
