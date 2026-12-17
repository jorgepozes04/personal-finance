# 3. Despesas do cartão contam no mês de vencimento da fatura

**Situação:** aceita em 2026-12-17

## Contexto

Uma compra parcelada pode ser contabilizada no mês da compra ou nos meses em que o dinheiro sai.

## Decisão

Cada parcela é despesa do mês em que sua fatura vence. Pagar a fatura apenas a marca como paga, sem criar outra despesa.

## Consequências

- O resultado do mês reflete o dinheiro que de fato sai, e os compromissos futuros ficam visíveis.
- Uma compra feita em dezembro pode aparecer só em janeiro, e a interface precisa deixar isso claro.
- Os relatórios somam lançamentos e parcelas, nunca pagamentos de fatura.
