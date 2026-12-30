# Personal Finance

[![CI](https://github.com/jorgepozes04/personal-finance/actions/workflows/ci.yml/badge.svg)](https://github.com/jorgepozes04/personal-finance/actions/workflows/ci.yml)

Aplicação web de controle financeiro pessoal: entradas, saídas, despesas fixas, cartão de crédito com parcelas e dashboards.

**Situação:** versão 1.0. Você registra entradas, saídas, lançamentos fixos e compras parceladas no cartão,
e acompanha vencimentos, resultado do mês e despesas por categoria.

## Telas

As imagens mostram a conta de demonstração, com dados fictícios.

![Página inicial com vencimentos, resumo do mês, gráfico dos últimos 12 meses e despesas por categoria](docs/screenshots/inicio.png)

| Lançamentos do mês | Fixos |
| --- | --- |
| ![Lançamentos de um mês, com vencimento, situação e botão para desfazer](docs/screenshots/lancamentos.png) | ![Lista de lançamentos fixos](docs/screenshots/fixos.png) |

| Cartão | Fatura |
| --- | --- |
| ![Cartão com limite disponível e lista de faturas](docs/screenshots/cartao.png) | ![Fatura fechada com as parcelas de cada compra](docs/screenshots/fatura.png) |

<table>
  <tr>
    <td width="280"><img src="docs/screenshots/inicio-celular.png" width="260" alt="Página inicial em um celular"></td>
    <td>No celular, a mesma aplicação se ajusta à largura da tela: os quadros do resumo ficam um embaixo do outro.</td>
  </tr>
</table>

## Tecnologias

- **Backend:** Java 21, Spring Boot 4, Spring Security, PostgreSQL, Flyway
- **Frontend:** React, TypeScript, Vite, React Router, TanStack Query, Tailwind CSS
- **Testes:** JUnit, Testcontainers, Vitest, Testing Library
- **Infraestrutura:** Docker Compose, GitHub Actions

## Como executar

```bash
git clone https://github.com/jorgepozes04/personal-finance.git
cd personal-finance
cp .env.example .env
```

Antes de subir o banco pela primeira vez, troque `POSTGRES_USER` e `POSTGRES_PASSWORD` no `.env`. O Docker Compose e a API leem as credenciais de lá, e o `.env` nunca é versionado. Elas só valem na criação do banco: para trocá-las depois, altere a senha dentro do PostgreSQL ou recrie o volume, o que apaga os dados.

Nos dois caminhos abaixo, o banco publica a porta 5432 na sua máquina. Se ela estiver ocupada, altere `POSTGRES_PORT` no `.env`.

### Com Docker

Você só precisa do Git e do Docker em execução. Para começar com dados de exemplo, defina `DEMO_DATA=true` no `.env`. Depois:

```bash
docker compose --profile app up -d --build --wait
```

Abra http://localhost:8000 e crie a sua conta. Se a porta 8000 estiver ocupada, altere `APP_PORT` no `.env`.

Com `DEMO_DATA=true`, você também pode entrar na conta de demonstração, com doze meses de dados fictícios até o dia em que ela foi criada:

- **E-mail:** `demo@example.com`
- **Senha:** `demonstracao`

A senha é pública, então use essa conta somente para demonstração local. Depois de criada, ela continua no banco mesmo que você volte `DEMO_DATA` para `false`.

Os contêineres não reiniciam sozinhos: depois de religar o computador, rode o mesmo comando. Para parar, use `docker compose --profile app down`, que mantém os dados.

### Para desenvolver

Você precisa de Java 21, Node.js 26 e Docker em execução. Suba apenas o banco:

```bash
docker compose up -d --wait
```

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

Abra http://localhost:5173. Você verá a tela de login, com o aviso "Servidor online" e o link "Criar conta". Cadastre-se para entrar; a página inicial mostra uma saudação com o seu nome. As sessões ficam em memória, então reiniciar a API encerra o login. `DEMO_DATA=true` no `.env` também vale aqui.

No PowerShell, use `.\mvnw.cmd` no lugar de `./mvnw`. Se o PowerShell bloquear o `npm`, use `npm.cmd`.

### Sessão e acesso pela rede

A sessão expira: depois de 2h sem uso ou 12h após o login, mesmo em uso, é preciso entrar de novo. Para mudar os prazos, defina `SESSION_IDLE_TIMEOUT` e `SESSION_MAX_AGE` no `.env`. Escreva sempre a unidade (`2h`, `12h`): um número sozinho vale segundos no primeiro e milissegundos no segundo.

Se publicar a aplicação atrás de um *proxy* reverso, defina também `REAL_IP_FROM` com o endereço dele; sem isso, os limites por endereço valem para todos os visitantes juntos. Leia antes os cuidados e os demais limites na [decisão 10](docs/adr/0010-public-exposure-protections.md).

## Backup e restauração

Os dados ficam em um volume do Docker. **`docker compose down -v` apaga esse volume, e com ele todos os dados.** Faça backup com regularidade e sempre antes de trocar a versão principal (*major*) do PostgreSQL: a versão nova não abre o banco da antiga, então é preciso fazer o backup, recriar o volume e restaurar.

Com o banco no ar, gere o backup, trocando `<usuário>` e `<banco>` pelos valores de `POSTGRES_USER` e `POSTGRES_DB` do `.env`. O nome do arquivo leva a data, para que um backup novo não apague os dos dias anteriores:

```bash
docker compose exec -T postgres pg_dump -Fc -U <usuário> <banco> > "backup-$(date +%F).dump"
```

Para restaurar, pare antes a API (`docker compose --profile app stop api`, ou `Ctrl+C` se ela roda pelo `mvnw`). O comando substitui o conteúdo do banco pelo do arquivo; se falhar, nada muda. Troque `AAAA-MM-DD` pela data do backup:

```bash
docker compose exec -T postgres pg_restore -U <usuário> -d <banco> --clean --if-exists --single-transaction < backup-AAAA-MM-DD.dump
```

Depois, inicie a API de novo.

No PowerShell, não existe `<`, e no Windows PowerShell o `>` corrompe o arquivo. Gere o arquivo dentro do contêiner e copie:

```powershell
docker compose exec -T postgres pg_dump -Fc -U <usuário> -f /tmp/backup.dump <banco>
docker compose cp postgres:/tmp/backup.dump "backup-$(Get-Date -Format yyyy-MM-dd).dump"
docker compose exec -T postgres rm /tmp/backup.dump
```

E, para restaurar, faça o caminho inverso:

```powershell
docker compose cp backup-AAAA-MM-DD.dump postgres:/tmp/backup.dump
docker compose exec -T postgres pg_restore -U <usuário> -d <banco> --clean --if-exists --single-transaction /tmp/backup.dump
docker compose exec -T postgres rm /tmp/backup.dump
```

Se o banco já passou por migrações mais novas que o backup, a restauração pode falhar. Nesse caso, recrie-o vazio antes de restaurar:

```bash
docker compose exec postgres dropdb -U <usuário> <banco>
docker compose exec postgres createdb -U <usuário> <banco>
```

O arquivo contém os seus dados financeiros: guarde-o fora do repositório, em lugar seguro.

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

Os testes do backend usam um PostgreSQL temporário, então o Docker precisa estar em execução. Eles rodam sem os dados de exemplo, mesmo com `DEMO_DATA=true` no `.env`.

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

Os testes de ponta a ponta usam um navegador contra a aplicação completa, então suba-a antes [com Docker](#com-docker). Além do Docker, eles precisam do Node.js 26. Cada execução cadastra uma conta nova no banco.

```bash
cd e2e
npm ci
npx playwright install chromium
npm test
```

`npm run unit` testa o cálculo das datas do fluxo e não precisa da aplicação no ar. Se ela estiver em outro endereço, defina `E2E_BASE_URL` (o padrão é `http://127.0.0.1:8000`); para usar um navegador já instalado, defina `E2E_CHANNEL`, por exemplo `msedge` ou `chrome`, e pule o `playwright install`.

Para refazer as imagens deste README, suba a aplicação com `DEMO_DATA=true` e rode `npm run screenshots` em `e2e/`.

## Estrutura

```
backend/    API Spring Boot e migrações do banco
frontend/   aplicação React
e2e/        testes de ponta a ponta e imagens do README (Playwright)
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
dashboard/     resumo, gráficos e vencimentos da página inicial
demo/          dados da conta de demonstração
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
- [x] Etapa 6: versão 1.0

O detalhamento está no [design do projeto](docs/superpowers/specs/2026-12-17-personal-finance-design.md), nas [decisões de arquitetura](docs/adr) e nas [issues](https://github.com/jorgepozes04/personal-finance/issues).

## Próximos passos

Ficaram para depois da versão 1.0:

- contas e saldo bancário, orçamentos e metas, importação OFX/CSV;
- recuperação de senha por e-mail e verificação de e-mail, obrigatórias antes de abrir o cadastro na nuvem;
- estornos e pagamento parcial de fatura;
- assinaturas automáticas no cartão (por enquanto, lança-se uma compra por mês);
- deploy na nuvem.

## Licença

[MIT](LICENSE)
