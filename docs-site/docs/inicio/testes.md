---
title: Testes e validação
description: Comandos para executar os testes, gerar a cobertura e validar mudanças no portal.
---

## Executar com Java 25

```powershell
.\gradlew.bat test
.\gradlew.bat build
```

| Suíte | Evidência |
| --- | --- |
| `IssuanceInputTests` | Normalização decimal e limites de emissão. |
| `BoletoStatusTests` | Vencimento e estados terminais. |
| `BoletoPaymentLabApplicationTests` | Inicialização do contexto Spring. |
| `BoletoPostgresTests` | Rotas HTTP, JWT, idempotência, concorrência, auditoria, falha de PDF e disponibilidade durante erro OTLP. |
| `CollectionSlipApiTests` | PDF de demonstração do Banco do Brasil por HTTP: conteúdo, campos inválidos, falha de renderização, concorrência e ausência de gravação e de dados pessoais nos logs (T7). |
| `ApiAuthorizationTests` | Escopo exigido em cada rota protegida, JWTs inválidos e rotas não declaradas (SEC-S01 a SEC-S03). |
| `KeycloakRealmTests` | Escopos e audiência dos tokens emitidos pelo Keycloak com o realm versionado (SEC-S05). |
| `BoletoEventsPostgresTests` | Retentativa, ordem de publicação, concorrência no Outbox e deduplicação. |
| `LegacyDatabaseUpgradeTests` | Migração da V1 à versão atual no PostgreSQL, preservando o UUID e a data de vencimento de um registro existente. |
| `OutboxAuditMigrationTests` | Migração V4–V5 com eventos legados, rejeição de relações divergentes e rollback do DDL nos cenários S17–S19. |

Os cenários SEC estão na
[especificação de autorização](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/oauth2-authorization-tests.md).
O SEC-S04, que confirma que um comando rejeitado não altera boletos, fica em
`BoletoPostgresTests`.

As suítes de PostgreSQL, Kafka e Keycloak usam Testcontainers e exigem um daemon
Docker acessível. Os bancos e esquemas `bpl_it_*` são criados no PostgreSQL
descartável. O Kafka de Testcontainers usa tópico e grupo próprios.
Consulte a [arquitetura de testes](./arquitetura-de-testes.md#containers-e-assincronia)
para o ciclo de vida dos contêineres e o isolamento do banco de desenvolvimento.
A consulta opcional de trace ainda requer `BPL_IT_JAEGER_QUERY` e
`BPL_IT_JAEGER_OTLP` quando um Jaeger local estiver disponível.

## Cobertura de testes

O JaCoCo consolida `test` e `integrationTest`. Consulte [Arquitetura de testes e qualidade](./arquitetura-de-testes.md) e [Qualidade e cobertura](./cobertura.md) para comandos, relatórios e integração com o Codecov.

## Validar mudanças no portal

```powershell
npm --prefix docs-site ci
npm --prefix docs-site run typecheck
npm --prefix docs-site run build
npm --prefix docs-site run serve
```

O build falha quando encontra links quebrados. Use a versão estática para
conferir a pesquisa local e o render dos diagramas. O CI de documentação
executa a instalação, a checagem TypeScript e o build, sem etapa de publicação.
