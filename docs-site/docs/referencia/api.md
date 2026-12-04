---
title: API REST
description: Rotas, escopos, exemplos de requisição e formato de erro da API REST de boletos.
---

import useBaseUrl from '@docusaurus/useBaseUrl';

A base local padrão é `http://127.0.0.1:8080`. As rotas de boleto exigem
`Authorization: Bearer <token-local>`. Use o cliente OIDC com o escopo da
operação. Os exemplos abaixo usam dados fictícios. Ajuste o vencimento
para uma data futura ao testar.

| Método e rota | Escopo | Respostas da operação |
| --- | --- | --- |
| `POST /api/v1/boletos` | `boletos:issue` | `201` nova emissão, `200` replay, `400` entrada inválida, `409` conflito, `503` falha de acesso ao banco. |
| `GET /api/v1/boletos/{id}` | `boletos:read` | `200`, `400` UUID inválido, `404` inexistente. |
| `GET /api/v1/boletos/{id}/pdf` | `boletos:read` | `200` PDF, `400`, `404`, `500` falha na renderização. |
| `POST /api/v1/boletos/pdf` | `boletos:issue` | `200` PDF de demonstração, `400` campo inválido, `500` falha na renderização. |
| `GET /api/v1/boletos` | `boletos:list` | `200` página, `400` filtro ou paginação inválida. |
| `POST /api/v1/boletos/{id}/payments` | `boletos:pay` | `200` pagamento simulado, `400`, `404`, `409` estado inválido. |
| `POST /api/v1/boletos/{id}/cancellations` | `boletos:cancel` | `200` cancelado, `400`, `404`, `409` estado inválido. |
| `GET /api/v1/boletos/{id}/history` | `boletos:audit` | `200` histórico, `400`, `404`. |

Todas as rotas protegidas podem retornar `401 UNAUTHORIZED` ou
`403 FORBIDDEN`. Uma indisponibilidade de persistência reconhecida pela
API pode retornar `503 DATABASE_UNAVAILABLE`.

## Reprocessar um registro do tópico de falhas

Com os eventos Kafka habilitados, as rotas operacionais exigem um token com
o escopo `ops:kafka-replay` e a audiência da API. Use a partição e o offset
**no tópico DLT**.

```http
PUT /api/v1/ops/kafka/replays/483902da-b36a-4d21-ac62-fd9d6fb00355 HTTP/1.1
Authorization: Bearer <token-local>
Content-Type: application/json

{"partition":0,"offset":7}
```

O comando retorna `200` após confirmação de publicação pelo Kafka. Consulte
o mesmo caminho com `GET` para ver `brokerConfirmedAt`, `attempts` e
`processed`. O campo `processed` indica a existência de um recibo para o
evento. Respostas possíveis incluem `400` para entrada inválida, `404` para
registro ou solicitação inexistente, `409` para UUID reutilizado com outras
coordenadas, `422` para identidade não verificável e `503` para falha
operacional. Em caso de resultado ambíguo, reutilize o mesmo UUID.
Veja o [fluxo de recuperação](./eventos.md).

## Emitir ou repetir uma emissão

```http
POST /api/v1/boletos HTTP/1.1
Host: 127.0.0.1:8080
Authorization: Bearer <token-local>
Content-Type: application/json
Idempotency-Key: demo-emissao-001

{"customerId":"cliente-ficticio-001","amount":42.50,"dueDate":"2099-12-31"}
```

O corpo contém apenas `customerId`, `amount` e `dueDate`. O identificador
de cliente aceita 1 a 120 letras ASCII, algarismos, pontos, hífens ou
sublinhados. O valor é um número JSON e a data segue `AAAA-MM-DD`. Campos
desconhecidos e campos JSON duplicados são rejeitados.

A nova emissão retorna `201 Created` e o cabeçalho
`Location: /api/v1/boletos/765af9bc-8430-49e5-9e79-6317fe26e8ed`.
O corpo abaixo também ilustra a consulta por UUID. O replay com dados
equivalentes retorna `200` e o mesmo UUID.

```json
{
  "id": "765af9bc-8430-49e5-9e79-6317fe26e8ed",
  "customerId": "cliente-ficticio-001",
  "amount": 42.50,
  "currency": "BRL",
  "dueDate": "2099-12-31",
  "status": "EMITIDO",
  "issuedAt": "2026-11-21T14:00:00Z"
}
```

Consulte [Idempotência e concorrência](../arquitetura/idempotencia.md) para
replays após o vencimento e a diferença entre os dois conflitos de chave.

## Consultar, baixar o PDF e listar

```http
GET /api/v1/boletos/765af9bc-8430-49e5-9e79-6317fe26e8ed
GET /api/v1/boletos/765af9bc-8430-49e5-9e79-6317fe26e8ed/pdf
GET /api/v1/boletos?customerId=cliente-ficticio-001&status=EMITIDO&page=0&size=20&sort=issuedAt,desc
```

As linhas acima representam requisições separadas. A rota de PDF envia
`application/pdf` com `Content-Disposition: attachment`, e o nome segue
`boleto-{id}.pdf`. O corpo é o PDF binário.

A listagem retorna `content` com boletos no formato da consulta e metadados
`page`, `size`, `totalElements` e `totalPages`. Uma busca vazia pode retornar:

```json
{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}
```

| Parâmetro | Semântica |
| --- | --- |
| `customerId` | Filtro opcional pelo cliente fictício. |
| `status` | Estado efetivo. Aceita `EMITIDO`, `PAGO`, `VENCIDO` ou `CANCELADO`. |
| `from`, `to` | Datas inclusivas de emissão no fuso `America/Sao_Paulo`, no formato `AAAA-MM-DD`. |
| `page`, `size` | Índice iniciado em zero. Padrão `0` e `20`. Tamanho de 1 a 100 e limite de 100.000 para `page × size`. |
| `sort` | Campo e direção separados por vírgula. Padrão `issuedAt,desc`. Campos `issuedAt`, `dueDate`, `amount` e `id`, com `asc` ou `desc`. O UUID resolve empates. |

## Gerar o boleto de demonstração do Banco do Brasil

`POST /api/v1/boletos/pdf` recebe dados fictícios e devolve um PDF A4 com recibo
do pagador, ficha de compensação, código de barras e linha digitável. As duas
vias trazem o aviso "SEM VALOR PARA PAGAMENTO — AMBIENTE DE TESTES". A operação
não registra título no banco, não grava dados e não usa `Idempotency-Key`.

```http
POST /api/v1/boletos/pdf HTTP/1.1
Host: 127.0.0.1:8080
Authorization: Bearer <token-local>
Content-Type: application/json

{
  "bankCode": "001",
  "agreement": "0500",
  "sequence": "9401448",
  "branch": "1606",
  "account": "06809350",
  "portfolio": "31",
  "beneficiary": {
    "name": "Beneficiário de Teste",
    "taxId": "00000000000000",
    "address": "Rua de Teste, 1",
    "city": "Cidade Modelo",
    "state": "SP",
    "postalCode": "00000000"
  },
  "payer": {
    "name": "Pagador de Teste",
    "taxId": "00000000000",
    "address": "Rua de Teste, 2",
    "city": "Cidade Modelo",
    "state": "SP",
    "postalCode": "00000000"
  },
  "documentNumber": "LAB-001",
  "documentType": "DM",
  "documentDate": "2026-12-01",
  "processingDate": "2026-12-01",
  "dueDate": "2026-12-15",
  "amount": 125.5,
  "instructions": "Documento de demonstração."
}
```

A resposta `200` usa `application/pdf`, o nome `boleto-demonstracao.pdf` e
`Cache-Control: no-store`.

| Campo | Regra |
| --- | --- |
| `bankCode` | Somente `001`. |
| `agreement`, `sequence` | Convênio de 4, 6 ou 7 dígitos, com sequência de 7, 5 ou 10 dígitos, nessa ordem. Convênio de 7 dígitos deve ser maior que 1000000. |
| `branch`, `account`, `portfolio` | 4, 8 e 2 dígitos. Agência e conta sem dígito verificador. |
| `beneficiary`, `payer` | `name`, `taxId`, `address`, `city`, `state` e `postalCode`, todos obrigatórios. |
| `guarantor` | Opcional, com `name` e `taxId`. |
| `taxId` | Formato de CPF ou CNPJ sem pontuação. Os dígitos verificadores não são conferidos. |
| `documentNumber`, `documentType` | Texto em uma linha. |
| `documentDate`, `processingDate`, `dueDate` | Datas `AAAA-MM-DD`. O vencimento vai de 2000-07-03 ao fim do ciclo atual do fator de vencimento. |
| `amount` | Número JSON de 0,01 a 99.999.999,99, sem fração de centavo. |
| `instructions` | Opcional, até três linhas impressas. |

A API calcula o código de barras, a linha digitável e os dígitos verificadores e
rejeita campos desconhecidos. Um texto que não cabe no espaço impresso também é
rejeitado, sem corte. O erro `400` informa o primeiro campo inválido, sem repetir
o valor enviado:

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "The request is invalid.",
  "code": "INVALID_REQUEST",
  "errors": [
    {"field": "payer.taxId", "reason": "must have the shape of a CPF or CNPJ without punctuation"}
  ]
}
```

`errors` existe somente nesta rota e não aparece quando o JSON é ilegível ou tem
campos duplicados. As regras de cálculo estão na
[especificação](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/bb-collection-slip/BANK_RULES.md).

## Simular pagamento, cancelar e consultar histórico

```http
POST /api/v1/boletos/765af9bc-8430-49e5-9e79-6317fe26e8ed/payments
POST /api/v1/boletos/765af9bc-8430-49e5-9e79-6317fe26e8ed/cancellations
GET /api/v1/boletos/765af9bc-8430-49e5-9e79-6317fe26e8ed/history
```

Os comandos aceitam requisição sem corpo e devolvem o DTO do boleto com
`PAGO` ou `CANCELADO`. Use boletos distintos ao testar os dois comandos,
pois ambos exigem estado `EMITIDO`. O histórico devolve um array de objetos:

```json
[
  {
    "eventId": "91d3d7c7-e049-4760-8b07-fc85d62142c5",
    "eventType": "BOLETO_ISSUED",
    "timestamp": "2026-11-21T14:00:00Z",
    "source": "API",
    "previousStatus": null,
    "newStatus": "EMITIDO",
    "correlationId": "68c163576f864c19b8d5353fc107bbb7"
  }
]
```

## Formato de erro

Os erros tratados usam `application/problem+json` e o campo estável
`code`. Respostas podem omitir `detail`, como nos erros de autenticação.

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "Issuance is in progress. Retry after the indicated delay.",
  "code": "OPERATION_IN_PROGRESS"
}
```

| Código | HTTP | Ação |
| --- | --- | --- |
| `INVALID_REQUEST` | 400 | Corrigir corpo, chave, data, UUID ou parâmetros. |
| `UNAUTHORIZED` | 401 | Fornecer JWT válido para o emissor e audiência configurados. |
| `FORBIDDEN` | 403 | Usar um cliente com o escopo da operação. |
| `BOLETO_NOT_FOUND` | 404 | Conferir o UUID. |
| `IDEMPOTENCY_CONFLICT` | 409 | Corrigir o uso da chave para combinar com a emissão original. |
| `OPERATION_IN_PROGRESS` | 409 | Repetir após `Retry-After: 1`. |
| `INVALID_STATE_TRANSITION` | 409 | Consultar o estado atual antes de enviar outro comando. |
| `PDF_RENDER_FAILED` | 500 | Tentar novamente a requisição de PDF. |
| `DATABASE_UNAVAILABLE` | 503 | Verificar o banco e repetir de acordo com a semântica da operação. |

Para configurar um cliente e obter um token, consulte
[Segurança](../operacao/seguranca.md).

## Como manter a referência

O contrato atual é documentado a partir de `BoletoController`,
`CollectionSlipController`, `IssueBoletoRequest`, `CollectionSlipRequest`,
`BoletoErrorHandler` e `BoletoSecurity`, com exemplos
na coleção Postman e testes HTTP com PostgreSQL. Ao alterar uma rota,
atualize essas referências na mesma revisão e confirme códigos de resposta,
validação, escopos e exemplos nos testes correspondentes.

O contrato gerado em **OpenAPI 3.0.4** está disponível para
<a href={useBaseUrl('/openapi/boleto-payment-lab-v1.yaml')}>consulta e download</a>.
Abra o YAML em uma instância confiável do Swagger Editor para navegar pela
referência estática. O CI verifica divergências entre a API e o arquivo.

Para habilitar o Swagger UI na aplicação local, defina
`BPL_OPENAPI_ENABLED=true` no processo Spring antes de inicializá-lo. Abra
`http://127.0.0.1:8080/swagger-ui/index.html` e ajuste a porta se necessário.
O JSON fica em `/v3/api-docs`. A documentação de runtime fica desabilitada
por padrão.

Obtenha um access token com `client_credentials` no endpoint do realm
`boleto-lab`, seguindo o [guia de segurança](../operacao/seguranca.md).
No Swagger UI, use **Authorize → bearerJwt** e cole somente o access
token. Use Postman ou cURL para a troca de credenciais. O issuer padrão é
`http://127.0.0.1:8180/realms/boleto-lab` e a audiência é `boleto-api`.
Para executar exemplos, use a [coleção Postman local](../inicio/executar.md#usar-o-postman).

## Mapeamento de erros

O filtro de segurança trata credenciais e escopos. O advice MVC trata as falhas conhecidas da API. Consulte a seção [Formato de erro](#formato-de-erro) e [Segurança](../operacao/seguranca.md).

```mermaid
flowchart TD
  accTitle: Origem e resposta dos erros HTTP
  accDescr: O filtro de segurança trata credenciais e escopos.
  R["Requisição"] --> S{"Spring Security autoriza?"}
  S -->|"Token ausente ou inválido"| U["401 UNAUTHORIZED"]
  S -->|"Escopo insuficiente"| F["403 FORBIDDEN"]
  S -->|"Sim"| C["Controller e caso de uso"]
  C --> H["BoletoErrorHandler para falhas mapeadas"]
  H --> V["400 entrada inválida ou 404 UUID ausente no banco"]
  H --> I["409 conflito de idempotência ou de estado"]
  H --> D["500 falha PDF ou 503 persistência indisponível"]
```

## Revisões técnicas

Com o escopo `boletos:audit`, consulte `GET /api/v1/boletos/{id}/revisions`, `GET /api/v1/boletos/{id}/revisions/{revision}` ou `GET /api/v1/boletos/{id}/revisions/compare?from=39&to=42`. A lista aceita `before` e `size`. As respostas e regras de histórico estão descritas em [Auditoria e Histórico de Entidades](../arquitetura/auditoria.md#consultas).
