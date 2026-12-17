# 1. Monólito organizado por funcionalidade

**Situação:** aceita em 2026-12-17

## Contexto

A aplicação tem um domínio pequeno, uma pessoa desenvolvendo e um único banco.

## Decisão

O backend é uma aplicação Spring Boot única. Os pacotes seguem as funcionalidades (`transaction`, `card`, `dashboard`), e não as camadas técnicas.

## Consequências

- Execução, testes e publicação ficam simples.
- O código de cada funcionalidade fica junto.
- As fronteiras entre pacotes dependem de disciplina, porque o compilador não as impõe.
