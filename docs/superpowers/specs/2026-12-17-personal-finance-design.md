# Design: controle financeiro pessoal

**Data:** 2026-12-17 · **Situação:** aprovado

## Objetivo

Registrar entradas e saídas (salário, despesas fixas, pagamentos eventuais, cartão de crédito) e acompanhar tudo em dashboards. O projeto atende ao uso próprio e serve de portfólio: precisa funcionar no dia a dia e ter histórico, testes e documentação bem cuidados.

## Escopo da v1

**Inclui:** cadastro e login, categorias, lançamentos avulsos, lançamentos fixos, cartões, compras parceladas, faturas, dashboard e dados de demonstração.

**Fica para depois:**

- contas e saldo bancário, orçamentos e metas, importação OFX/CSV;
- recuperação de senha por e-mail (obrigatória antes de abrir o cadastro na nuvem);
- estornos e pagamento parcial de fatura;
- assinaturas automáticas no cartão (na v1, lança-se uma compra por mês);
- deploy na nuvem.

Sem contas bancárias, o dashboard mostra o **resultado do mês** (entradas menos saídas), não o saldo do banco.

## Abordagens consideradas

| Abordagem | Vantagem | Desvantagem |
|---|---|---|
| **API Spring Boot + React (escolhida)** | Dashboards interativos e API reutilizável em um futuro app móvel | Duas bases de código |
| API Spring Boot + Angular | Estrutura próxima do Spring | Curva de aprendizado maior |
| Thymeleaf + HTMX | Quase tudo em Java, publicação simples | Menos fluido em telas muito interativas |

## Arquitetura

| Tema | Decisão | Motivo |
|---|---|---|
| Backend | Java 21, Spring Boot 4.2, Maven Wrapper | Versão LTS do Java e ecossistema maduro |
| Organização | Monólito dividido por funcionalidade | Microsserviços só trariam custo neste tamanho |
| Banco | PostgreSQL + Flyway | O mesmo banco no ambiente local, nos testes e na nuvem |
| Login | Spring Security, sessão em cookie `HttpOnly`, proteção CSRF | Mais simples e seguro que guardar JWT no navegador |
| Frontend | React, TypeScript, Vite, React Router, TanStack Query, Tailwind + shadcn/ui, Recharts | Conjunto conhecido, bom para formulários e gráficos |
| Contrato da API | OpenAPI, com tipos TypeScript gerados | Evita divergência entre backend e frontend |
| Testes | JUnit + Testcontainers, Vitest, Playwright | Regras, banco real, telas e fluxo completo |

Código, tabelas e commits ficam em inglês. Interface e documentação ficam em português.

## Modelo de domínio

- `User`: todos os dados pertencem a um usuário, e toda consulta filtra por ele.
- `Category`: nome, tipo (entrada/saída), cor, arquivada.
- `Transaction`: tipo, descrição, valor, vencimento, data de realização, situação (`PENDING`, `SETTLED`, `SKIPPED`), categoria e regra recorrente opcional.
- `RecurringRule`: valor previsto, dia do mês, início e fim opcional.
- `CreditCard`: nome, limite, dia de fechamento e dia de vencimento.
- `Invoice`: cartão, mês, fechamento, vencimento e data de pagamento.
- `CardPurchase` e `Installment`: a compra gera N parcelas, cada uma ligada a uma fatura.

## Regras financeiras

1. **Dinheiro:** `BigDecimal` no Java e `NUMERIC(12,2)` no banco, nunca `double`.
2. **Parcelas:** a soma é sempre igual ao total, e os centavos restantes vão para a primeira. R$ 100 em 3x = 33,34 + 33,33 + 33,33.
3. **Fatura da compra:** compra antes do dia de fechamento entra na fatura atual; no dia do fechamento ou depois, na seguinte.
4. **Mês da despesa:** é o do vencimento da fatura. Com fechamento dia 25 e vencimento dia 5, uma compra em 17/12 conta em janeiro.
5. **Sem duplicidade:** pagar a fatura a marca como paga, sem criar outra despesa.
6. **Meses curtos:** dia 31 vira o último dia do mês.
7. **Recorrência:** ocorrências nascem pendentes e o usuário confirma. São geradas para os próximos 12 meses ao criar a regra, ao iniciar a aplicação e diariamente. A restrição única `(rule_id, reference_month)` impede duplicatas.
8. **Editar uma regra fixa:** altera só ocorrências pendentes do mês atual em diante que não foram ajustadas manualmente.
9. **Fatura paga:** suas compras não podem ser editadas nem excluídas até o pagamento ser desfeito.

## Dashboard

Com seletor de mês e somas feitas no banco:

- entradas, saídas e resultado, com previsto e realizado;
- evolução dos últimos 12 meses;
- despesas por categoria, incluindo as parcelas do cartão;
- próximos vencimentos e atrasados;
- valor já comprometido em faturas futuras.

## Etapas

| Etapa | Entrega |
|---|---|
| 0. Fundação | Repositório, esqueletos do backend e do frontend, PostgreSQL no Docker, CI |
| 1. Acesso | Cadastro, login, logout, isolamento por usuário, layout base |
| 2. Lançamentos | Categorias iniciais, criar/editar/excluir, filtros por mês, confirmar pagamento |
| 3. Fixos | Regras recorrentes, ocorrências previstas, ajustar, pular |
| 4. Cartão | Cartões, compras parceladas, faturas, pagamento |
| 5. Dashboard | Indicadores e gráficos |
| 6. v1.0 | Dados de demonstração, testes ponta a ponta, imagens Docker, README com capturas de tela |

## Critérios de aceite da v1

- Testes das regras 2 a 9, com casos de virada de ano, fevereiro e centavos.
- Um usuário não acessa dados de outro, comprovado por teste.
- Fluxo completo automatizado: cadastrar, lançar salário, confirmar aluguel, comprar R$ 600 em 3x, pagar a fatura e conferir R$ 200 em cada mês, sem duplicar.
- Um clone limpo funciona seguindo apenas o README.
