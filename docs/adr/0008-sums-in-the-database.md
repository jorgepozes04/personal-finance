# 8. Somas do dashboard feitas no banco

**Situação:** aceita em 2026-12-23

## Contexto

O dashboard soma lançamentos e parcelas de cartão por mês, por categoria e por vencimento. Chamar os serviços de `transaction` e `card` e somar em memória carregaria todas as linhas do período a cada tela, e repetiria em cada gráfico a regra de que parcela conta no mês de vencimento da fatura (ADR 0003).

## Decisão

- A funcionalidade `dashboard` só lê. Ela consulta em SQL as tabelas de `transaction` e `card`, em vez de chamar seus serviços, e cada soma é uma única consulta, sempre filtrada pelo usuário (ADR 0004).
- Os gráficos convertem os valores para `number` somente na hora de desenhar. É uma exceção ao ADR 0005, que proíbe a conversão: o JSON continua levando strings, e nenhum valor exibido é calculado no frontend; os números servem só para o tamanho das barras.

## Consequências

- Uma mudança nessas tabelas precisa atualizar o `DashboardRepository`, e o compilador não avisa: quem pega o desvio são os testes de integração.
- As somas ficam no banco e o custo não cresce com o número de linhas trazidas para a aplicação.
- A regra do ADR 0003 existe em dois lugares, no serviço de faturas e nas consultas do dashboard, e os testes dos dois precisam concordar.
