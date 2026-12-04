---
sidebar_position: 6
title: Integração de IA — servidor MCP PostgreSQL
description: Como executar o servidor MCP opcional que consulta indicadores agregados do PostgreSQL.
---

O módulo opcional `boleto-analytics-mcp` expõe consultas analíticas **somente
leitura** sobre dados agregados do Boleto Payment Lab. Ele não participa da
emissão, não consome Kafka, não executa migrations e não oferece uma ferramenta
de SQL livre. A mudança é especificada em
[`specs/mcp-analytics.md`](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/mcp-analytics.md).

```mermaid
flowchart LR
    accTitle: Fluxo de leitura do MCP analítico
    accDescr: Um cliente autenticado invoca tools tipadas que leem views do PostgreSQL.
    Client[Cliente MCP autenticado] -->|Streamable HTTP + JWT| Mcp[boleto-analytics-mcp]
    Mcp -->|tools tipadas| Service[AnalyticsService]
    Service -->|SELECT parametrizado| Views[Views analytics]
    Views -->|leitura| Pg[(PostgreSQL)]
```

O diagrama descreve o serviço opcional. A API REST principal continua isolada
do processo analítico.

## Ferramentas disponíveis

| Ferramenta | Dados retornados |
| --- | --- |
| `get_boleto_summary` | total, valor total/médio e distribuição por status |
| `get_boletos_by_day` | dia, quantidade e valor agregado |
| `get_boletos_by_status` | status, quantidade, percentual e valor |
| `get_processing_metrics` | métricas que o modelo atual permite calcular |
| `get_outbox_metrics` | eventos publicados/pendentes e idade do pendente mais antigo |
| `get_database_health` | disponibilidade, latência e versão principal do PostgreSQL |

As consultas aceitam no máximo 366 dias; quando o período é omitido, usam os
30 dias-calendário anteriores. Os resultados não incluem identificadores de
clientes, documentos, payloads de eventos ou dados bancários.

## Segurança

O endpoint Streamable HTTP é `/mcp`, limitado por padrão a `127.0.0.1`. Ele
requer JWT válido para o emissor e audiência configurados, com o escopo
`analytics:read`. O Spring AI não fornece essa barreira automaticamente; ela é
aplicada pelo `AnalyticsSecurity` do módulo.

O banco usa a role separada `boleto_mcp_reader`, com `CONNECT`, `USAGE` no
schema `analytics` e `SELECT` apenas nas views autorizadas. A role inicia
transações como read-only e recebe `statement_timeout` de cinco segundos. O
script `infra/postgres/provision-mcp-reader.sql` deve ser executado por um
administrador **após** a migration V7 criar as views. Não inclua a senha da role
em arquivos versionados.

## Executar localmente

1. Inicie a aplicação principal uma vez para aplicar as migrações do
   [PostgreSQL](./dados.mdx), incluindo V7 e V8 do esquema analítico.
2. Provisione a role leitora com o script de infraestrutura e uma senha local
   segura.
3. Defina `MCP_DATABASE_URL`, `MCP_DATABASE_USERNAME`,
   `MCP_DATABASE_PASSWORD`, `MCP_AUTH_ISSUER`, `MCP_AUTH_AUDIENCE` e
   `MCP_AUTH_JWKS` no ambiente local.
4. Execute `./gradlew :boleto-analytics-mcp:bootRun` ou use o perfil Compose:

   ```powershell
   docker compose --profile mcp up --build analytics-mcp
   ```

O perfil expõe a porta apenas em loopback. Para acesso fora da máquina, é
necessário HTTPS, um gateway autenticado e rate limiting; essa política não é
implementada pelo laboratório.

No Compose base, o MCP valida o [issuer e a audiência próprios do MCP](./seguranca.md#emissor-e-jwks-no-keycloak).
No Postman, use a pasta **Analytics MCP** com um token local que inclua
`analytics:read`. A sequência de exemplo inicializa a sessão, confirma a
inicialização e consulta as ferramentas e a disponibilidade do banco.

## Clientes MCP

O aplicativo ou agente usa Streamable HTTP em
`http://127.0.0.1:8090/mcp` (ou na porta local configurada). No Keycloak
padrão, no realm `boleto-lab`, crie um cliente OpenID Connect distinto
para cada aplicativo:

1. Ative **Client authentication** e **Service accounts roles**. Desative
   **Standard flow**, **Direct access grants** e **Full scope allowed**.
2. Associe o client scope existente `analytics:read` como **Default**.
   Em **Client scopes**, adicione ao escopo dedicado do cliente um mapper
   **Audience** com **Included Custom Audience** igual a
   `boleto-analytics-mcp` e **Add to access token** habilitado.
3. Configure o aplicativo para pedir um token com
   `grant_type=client_credentials` por POST em
   `http://127.0.0.1:8180/realms/boleto-lab/protocol/openid-connect/token`.
   Autentique o cliente com o ID e o segredo usando HTTP Basic. Guarde o
   segredo na configuração local do aplicativo.
4. Envie o token como Bearer nas requisições MCP e renove-o antes de
   expirar. Use `initialize` seguido de `tools/list` para verificar a
   conexão. Sem token válido o servidor retorna 401. Um token com audiência
   válida, mas sem `analytics:read`, recebe 403.

A descoberta OAuth de recurso protegido é opcional. Quando
`MCP_OAUTH_ENABLED=true`, configure `MCP_OAUTH_RESOURCE` e
`MCP_AUTH_ISSUER` com identificadores HTTPS. No Compose local, o cliente
pode obter o token diretamente no Keycloak e enviá-lo ao MCP.

## Testes

```powershell
./gradlew :boleto-analytics-mcp:test
./gradlew :boleto-analytics-mcp:jacocoTestReport
```

Os testes incluem validação de períodos, agregações, PostgreSQL real com
Testcontainers, concessões read-only e contrato HTTP MCP (autenticação,
autorização e descoberta de ferramentas). Eles não usam um banco local.

Consulte também [dados e migrations](dados.mdx),
[segurança](seguranca.md) e [observabilidade](observabilidade.md).
