# 9. Versão dos registros editáveis

**Situação:** aceita em 2026-12-29

## Contexto

Um formulário aberto em outra aba ou dispositivo podia sobrescrever, sem aviso, uma alteração feita depois que ele foi aberto. O bloqueio de linha só ordena as escritas que acontecem ao mesmo tempo; não sabe de que dados o formulário partiu.

## Decisão

- Lançamentos, cartões, categorias, compras no cartão e lançamentos fixos têm uma coluna `version`, incrementada pelo próprio domínio, e só quando um método de edição muda de fato algum valor. Valores em dinheiro são comparados com `compareTo`.

| Registro | O que muda a versão |
| --- | --- |
| Lançamento | categoria, descrição, valor ou vencimento |
| Cartão | nome, limite, dia de fechamento, dia de vencimento, arquivar ou restaurar |
| Categoria | nome, cor, arquivar ou restaurar |
| Compra no cartão | cartão, categoria, descrição, valor, número de parcelas ou data |
| Lançamento fixo | categoria, descrição, valor, dia, início ou fim |

- Quitar, desfazer a quitação e pular não mudam a versão. Reativar um mês pulado também não, a menos que ele receba valores diferentes do fixo ([decisão 7](0007-stored-occurrences.md)).
- Editar um lançamento fixo muda também a versão das ocorrências que ele altera.
- A edição envia a versão que o formulário tinha ao ser aberto, e a API a confere sob o bloqueio pessimista da linha. Se for antiga, responde 409 com `code: "STALE_VERSION"`. A tela mantém o que foi digitado até a pessoa pedir "Carregar a versão atual".
- Não usamos o `@Version` do JPA: ele incrementa a cada escrita, então quitar um lançamento ou pagar uma fatura invalidaria um formulário de edição aberto, sem que nada do que ele edita tivesse mudado.
- Esperas por bloqueio de linha têm limite (`app.database.lock-timeout`, 10s). Estourado o limite, ou em caso de *deadlock*, a resposta é 409 "Os dados mudaram enquanto você salvava. Tente de novo.".

## Consequências

- Um campo editável novo precisa entrar na comparação do método de edição; o compilador não avisa.
- A exclusão e as ações de situação (quitar, pular, pagar fatura) não conferem a versão.
- O `lock_timeout` é aplicado a todas as conexões do pool, inclusive as do Flyway: uma migração que espere mais de 10s por um bloqueio falha, e a API não inicia.
