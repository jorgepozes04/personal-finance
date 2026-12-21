# 7. Ocorrências dos lançamentos fixos gravadas no banco

**Situação:** aceita em 2026-12-21

## Contexto

Um lançamento fixo se repete todo mês. Suas ocorrências poderiam ser calculadas a cada leitura, a partir da regra, ou gravadas como linhas. Mas cada mês tem vida própria: pode ser pago, ter o valor ajustado ou ser pulado, e editar a regra não pode mudar o que já foi pago.

## Decisão

- Cada ocorrência é uma linha de `transactions` que aponta para a regra (`rule_id`) e guarda o mês que representa (`reference_month`). A lista do mês, a edição e o pagamento funcionam para ela como para qualquer lançamento.
- As linhas do mês atual e dos 11 seguintes são criadas ao salvar a regra, ao iniciar a aplicação e uma vez por dia. Um bloqueio na regra impede que duas gerações se atropelem, e a restrição única `(rule_id, reference_month)` é a garantia final contra duplicatas.
- Uma ocorrência não pode ser excluída, só pulada. Sem a linha, a próxima geração a criaria de novo. A linha pulada registra a escolha e pode ser reativada.
- Editar a regra altera só as ocorrências pendentes e não ajustadas, do mês atual em diante. A regra é bloqueada primeiro e as ocorrências depois, em ordem de mês. As condições ficam na própria consulta, para o PostgreSQL conferi-las de novo depois de esperar por um pagamento em andamento.
- Reativar um mês pulado, do atual em diante e não ajustado, aplica os valores atuais da regra, porque ele volta a ser uma ocorrência que a regra controla. Se o mês ficou fora do início e do fim da regra, a linha mantém os seus valores e passa a contar como ajustada; senão, a próxima edição da regra a apagaria. Meses passados, ajustados ou sem regra voltam como estavam. A regra também é bloqueada antes da ocorrência.
- Excluir a regra remove as ocorrências pendentes e puladas do mês atual em diante. As demais ficam como lançamentos comuns.
- A tarefa diária não tem sessão, então faz a única consulta que atravessa usuários, exceção à [decisão 4](0004-user-data-isolation.md). Ela lê só os ids da regra e do dono, e o resto do trabalho filtra por esse dono.

## Consequências

- Somas e filtros usam uma única tabela, sem calcular recorrência na leitura.
- Só existem ocorrências para os próximos 12 meses. Um mês mais distante aparece vazio até a geração chegar a ele.
- Se a aplicação ficar desligada, os meses que faltam são criados quando ela voltar, mas só do mês atual em diante.
- Toda mudança na regra precisa atualizar também as linhas já gravadas.
