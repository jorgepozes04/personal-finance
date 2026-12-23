# Personal Finance

[![CI](https://github.com/jorgepozes04/personal-finance/actions/workflows/ci.yml/badge.svg)](https://github.com/jorgepozes04/personal-finance/actions/workflows/ci.yml)

Aplicação web de controle financeiro pessoal: entradas, saídas, despesas fixas, cartão de crédito com parcelas e dashboards.

**Situação:** em desenvolvimento. A fundação, o acesso, os lançamentos, os fixos, os cartões e o dashboard estão prontos: API, banco, CI, cadastro, login, categorias, lançamentos de entradas e saídas, lançamentos fixos e cartão de crédito com faturas e o dashboard da página inicial. A próxima etapa é a versão 1.0: dados de demonstração, testes de ponta a ponta e imagens Docker.

## Tecnologias

- **Backend:** Java 21, Spring Boot 4, Spring Security, PostgreSQL, Flyway
- **Frontend:** React, TypeScript, Vite, React Router, TanStack Query, Tailwind CSS
- **Testes:** JUnit, Testcontainers, Vitest, Testing Library
- **Infraestrutura:** Docker Compose, GitHub Actions

## Como executar

Você precisa de Java 21, Node.js 26 e Docker em execução.

```bash
git clone https://github.com/jorgepozes04/personal-finance.git
cd personal-finance
cp .env.example .env
docker compose up -d --wait
```

Antes de subir o banco pela primeira vez, troque `POSTGRES_USER` e `POSTGRES_PASSWORD` no `.env`. O Docker Compose e a API leem as credenciais de lá, e o `.env` nunca é versionado. Elas só valem na criação do banco: para trocá-las depois, altere a senha dentro do PostgreSQL ou recrie o volume, o que apaga os dados.

Em um terminal, inicie a API:

```bash
cd backend
./mvnw spring-boot:run
```

Em outro, inicie o frontend:

```bash
cd frontend
npm ci
npm run dev
```

Abra http://localhost:5173. Você verá a tela de login, com o aviso "Servidor online" e o link "Criar conta". Cadastre-se para entrar; a página inicial mostra uma saudação com o seu nome. As sessões ficam em memória, então reiniciar a API encerra o login.

No PowerShell, use `.\mvnw.cmd` no lugar de `./mvnw`. Se o PowerShell bloquear o `npm`, use `npm.cmd`.

Se a porta 5432 estiver ocupada, altere `POSTGRES_PORT` no `.env`.

## O que já funciona

- **Categorias** (`/categorias`): toda conta nova começa com nove categorias, de entrada e de saída. Você cria categorias, edita nome e cor, arquiva e restaura. Elas nunca são excluídas, para que os lançamentos antigos mantenham a sua. O tipo não muda depois de criada, e o nome é único por tipo, mesmo entre as arquivadas.
- **Lançamentos** (`/lancamentos`): a lista mostra um mês por vez, pelo vencimento, com botões para o mês anterior e o próximo; o mês escolhido fica na URL. Você registra uma entrada ou uma saída com descrição, valor, vencimento e categoria (no valor, digite só os números: `123456` vira `1.234,56`; as datas são sempre dd/mm/aaaa, digitadas ou escolhidas no calendário), e pode marcá-la como já recebida ou paga. Na lista, "Marcar como pago" ou "Marcar como recebido" pede a data, já preenchida com a de hoje, e quita o lançamento; "Desfazer" volta a pendente. Cada lançamento pode ser editado e excluído, com confirmação; os que vêm de um fixo são pulados em vez de excluídos.
- **Fixos** (`/fixos`): você cadastra uma vez o que se repete todo mês, como salário ou aluguel, com valor, vencimento, início e, se quiser, fim. Do vencimento, só o dia conta: ele se repete todo mês. Em meses mais curtos, o dia 31 vira o último dia. Os lançamentos do mês atual e dos 11 seguintes aparecem em `/lancamentos` como pendentes, e os próximos são criados com o passar dos meses.
  - **Ajustar um mês:** edite o lançamento daquele mês. A mudança vale só para ele, e o fixo não o altera mais.
  - **Pular um mês:** use "Pular" na lista. O lançamento fica como "Pulado", e "Reativar" volta a pendente. Do mês atual em diante, ele volta com os dados atuais do fixo; se foi ajustado, se é de um mês passado ou se o fixo não vale mais para aquele mês, volta como estava.
  - **Mudar o fixo:** a edição vale para os lançamentos pendentes do mês atual em diante. Os pagos, pulados e ajustados não mudam.
  - **Encerrar ou excluir:** para encerrar um fixo, preencha o fim. Excluir remove também os lançamentos pendentes e pulados do mês atual em diante, até os ajustados; os demais ficam como lançamentos comuns.
- **Cartões** (`/cartoes`): você cadastra o cartão com limite, dia de fechamento e dia de vencimento; o limite disponível é o limite menos as compras ainda não pagas. Arquive o cartão para tirá-lo de uso; só é possível excluí-lo se não houver compras. Mudar os dias vale apenas para as faturas que ainda não foram criadas. Em meses curtos, a fatura pode vencer no próprio dia do fechamento.
  - **Compras parceladas:** registre a compra em até 24 parcelas. Os centavos que sobram da divisão vão para a primeira parcela. A compra entra na fatura conforme o dia de fechamento (no dia do fechamento ou depois, vai para a fatura seguinte), e cada parcela conta no mês do vencimento da fatura. O formulário mostra em que fatura cai a primeira parcela.
  - **Faturas:** cada fatura fica como Aberta, Fechada, Vencida ou Paga. Só dá para pagar a partir do fechamento, com data que não seja futura nem anterior ao fechamento. Pagar não cria outra despesa: o valor já entra no mês do vencimento. Uma fatura paga trava as suas compras até você desfazer o pagamento.
  - **Em `/lancamentos`:** a seção "Faturas" mostra as faturas que vencem no mês, junto dos lançamentos.
- **Início** (`/`): sob a saudação vêm os vencimentos, que não dependem do mês; depois, o seletor de mês (o mês escolhido fica em `?mes=`) controla o resumo, o gráfico e as categorias.
  - **Resumo do mês:** três quadros, Entradas, Saídas e Resultado, cada um com "Realizado" e "Previsto". O previsto é tudo o que vence no mês, menos o que foi pulado; as parcelas do cartão contam no mês do vencimento da fatura. O realizado é o que já foi quitado, mais as parcelas das faturas pagas. Pagar uma fatura não soma nada à parte, pois as parcelas já estavam no mês.
  - **Vencimentos:** "Atrasados" e "Próximos 7 dias" contam a partir de hoje, não do mês escolhido, e listam os lançamentos pendentes e as faturas não pagas, cada um com link para o item. "Comprometido em faturas futuras" soma as faturas não pagas que vencem depois do mês atual.
  - **Últimos 12 meses:** gráfico de barras de entradas e saídas, com os valores ao passar o mouse; "Ver tabela" abre os mesmos dados com o resultado de cada mês. Os valores são os previstos: tudo o que vence no mês, menos o que foi pulado.
  - **Despesas por categoria:** barras ordenadas da maior para a menor, no mês escolhido, incluindo as parcelas do cartão; os valores são os previstos, como no gráfico. As somas são feitas no banco ([decisão 8](docs/adr/0008-sums-in-the-database.md)).
- Cada pessoa vê apenas os próprios dados.

## Testes

Os testes do backend usam um PostgreSQL temporário, então o Docker precisa estar em execução.

```bash
cd backend
./mvnw verify
```

```bash
cd frontend
npm run lint
npm test
npm run build
```

Os testes do backend comparam a API com o contrato versionado (`backend/openapi.json`) e falham se ele estiver desatualizado. Depois de mudar controladores ou DTOs, regenere o contrato em `backend/` e os tipos em `frontend/`:

```bash
cd backend
./mvnw verify -Dit.test=OpenApiContractIT -Dopenapi.update=true
```

```bash
cd frontend
npm run api:types
```

## Estrutura

```
backend/    API Spring Boot e migrações do banco
frontend/   aplicação React
docs/       design do projeto, planos e decisões de arquitetura
```

O backend (`backend/src/main/java/com/personalfinance`) é dividido por funcionalidade e, dentro de cada uma, nas camadas do MVC ([decisão 6](docs/adr/0006-layers-inside-features.md)):

```
auth/          cadastro, login e segurança
user/          usuários
category/      categorias
transaction/   lançamentos
recurrence/    lançamentos fixos e criação dos lançamentos de cada mês
card/          cartões, compras parceladas e faturas
  controller/  rotas HTTP
  service/     regras de negócio
  repository/  acesso ao banco
  model/       entidades e enums
  dto/         dados que entram e saem pela API
  validation/  validações próprias da funcionalidade
shared/        configuração, banco, erros e validações comuns
```

O frontend (`frontend/src`) segue a mesma ideia:

```
features/      telas, por funcionalidade
components/    componentes usados por várias telas
layout/        estrutura comum das páginas
api/           chamadas ao backend
lib/           datas, dinheiro e utilitários
```

## Roteiro

- [x] Etapa 0: fundação
- [x] Etapa 1: cadastro e login
- [x] Etapa 2: categorias e lançamentos
- [x] Etapa 3: lançamentos fixos
- [x] Etapa 4: cartão de crédito e faturas
- [x] Etapa 5: dashboard
- [ ] Etapa 6: versão 1.0

O detalhamento está no [design do projeto](docs/superpowers/specs/2026-12-17-personal-finance-design.md), nas [decisões de arquitetura](docs/adr) e nas [issues](https://github.com/jorgepozes04/personal-finance/issues).

## Licença

[MIT](LICENSE)
