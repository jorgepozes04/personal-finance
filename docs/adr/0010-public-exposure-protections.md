# 10. Proteções para publicar a aplicação

**Situação:** aceita em 2026-12-29

## Contexto

Exposta à internet, a aplicação precisa resistir a tentativas de adivinhar senhas e a cadastros em massa, limitar a vida das sessões e saber o endereço e o protocolo reais de quem chega por um *proxy*.

## Decisão

**Login e cadastro**

- 5 senhas erradas para o mesmo e-mail em 15 minutos bloqueiam o login dele por 15 minutos. A chave é o e-mail normalizado, exista a conta ou não, então a resposta não revela quem tem cadastro. A tentativa é reservada antes de a senha ser conferida, para requisições em paralelo não passarem do limite. E-mails com mais de 254 caracteres não viram chave.
- 10 tentativas de cadastro por hora por endereço, válidas ou não.
- A senha não pode ter só espaços nem ser igual ao e-mail.

**Sessões**

- Sem uso, a sessão termina em 2h (`SESSION_IDLE_TIMEOUT`).
- Mesmo em uso, termina 12h depois do login (`SESSION_MAX_AGE`).
- Cada usuário tem no máximo 5 sessões: o sexto login encerra a usada há mais tempo.

**Borda (nginx)**

- Cabeçalhos `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` e `Referrer-Policy: same-origin`, sem a versão do nginx.
- Login e cadastro aceitam 30 requisições por minuto por endereço, com rajada de 20; acima disso, 429 em JSON.
- Do *actuator*, só `/actuator/health` passa.

**Cabeçalhos encaminhados**

- A API usa `server.forward-headers-strategy: native`: o Tomcat só aceita os cabeçalhos `X-Forwarded-*` vindos de endereços internos (redes privadas e *loopback*).
- O nginx envia à API `X-Forwarded-For` com o endereço que ele vê, substituindo o do cliente.
- Só quando a requisição chegou por HTTPS (`X-Forwarded-Proto: https`) os cookies são marcados como `Secure` e o HSTS é enviado. O HSTS sai apenas do nginx.

## Atrás de outro *proxy*

O contêiner web só escuta em `127.0.0.1`. Para publicar, é preciso um *proxy* reverso no *host*, que termine o TLS. Esse *proxy* deve:

- enviar `X-Forwarded-Proto: https`;
- acrescentar o endereço do cliente ao `X-Forwarded-For`, ou sobrescrevê-lo, e nunca repassar só o valor que o cliente mandou.

Sem mais configuração, todos os clientes chegam ao nginx pelo endereço do *gateway* do Docker, e os limites por endereço (o do nginx e o de cadastro) passam a valer para o site inteiro. Para evitar isso, defina `REAL_IP_FROM` no `.env` com o endereço ou o CIDR do *proxy*, em geral o *gateway* da rede do compose:

```bash
docker network inspect personal-finance_default --format '{{(index .IPAM.Config 0).Gateway}}'
```

Depois, rode `docker compose --profile app up -d --wait` e confira em `docker compose --profile app logs web` se o endereço registrado passou a ser o do cliente.

Cuidados:

- Uma faixa ampla deixa o cliente escolher o próprio endereço.
- Confiar no *gateway* é confiar também em qualquer processo do *host* que acesse `127.0.0.1:8000` diretamente.
- O endereço do *gateway* pode mudar quando a rede do compose é recriada: confira de novo depois de um `down`.

## Consequências

- Os limites de login e de cadastro e as sessões ficam na memória de uma única instância: reiniciar a API os zera, e réplicas não os compartilham.
- Quem souber o e-mail de alguém consegue bloquear o login dessa pessoa por 15 minutos.
- O HSTS vale por um ano e inclui os subdomínios.
- Antes de abrir o cadastro na nuvem, ainda faltam a recuperação de senha por e-mail, já prevista no [design do projeto](../superpowers/specs/2026-12-17-personal-finance-design.md), e a verificação de e-mail.
