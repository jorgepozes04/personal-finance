# 5. Contrato da API gerado por um teste

**Situação:** aceita em 2026-12-17

## Contexto

O frontend precisa de tipos que sigam a API, e escrevê-los à mão deixa os dois lados divergirem sem que ninguém perceba. O springdoc gera o documento OpenAPI a partir dos controladores, mas não deve fazer parte da aplicação em execução.

## Decisão

- O springdoc fica no escopo de teste. O teste `OpenApiContractIT` lê `/v3/api-docs` e compara com `backend/openapi.json`, que é versionado. `./mvnw verify -Dit.test=OpenApiContractIT -Dopenapi.update=true` regenera o arquivo.
- `npm run api:types` gera `frontend/src/api/schema.d.ts` a partir desse arquivo, e a CI falha se ele estiver desatualizado.
- O `openapi-typescript` roda por `npx` com versão fixa. Ele exige TypeScript 5, e instalá-lo ao lado do TypeScript 7 falha com `ERESOLVE`, então não entra no `package.json`.
- Valores monetários são strings (`"1234.56"`) no documento e na API, e o frontend nunca os converte para `number`.

## Consequências

- Mudar um controlador ou um DTO sem regenerar o contrato quebra o build, e o desvio aparece na revisão.
- Os tipos do frontend nascem do backend, e não o contrário.
- Rotas tratadas por filtros de segurança, como login e logout, não aparecem no documento.
- O `npx` baixa o gerador a cada execução, então a CI depende da rede.
