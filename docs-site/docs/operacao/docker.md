---
title: Infraestrutura Docker
description: Arquivos, perfis, portas e volumes do ambiente Docker Compose do laboratório.
---

Todo o ambiente local pertence a um único projeto Compose,
`boleto-payment-lab`, com um único servidor PostgreSQL.
`docker compose up -d` inicia só o núcleo: PostgreSQL, Keycloak, Kafka com o
provisionador e Jaeger. Os demais serviços dependem de um perfil. As portas
publicadas usam `127.0.0.1`.

| Serviço | Imagem | Acesso no host |
| --- | --- | --- |
| PostgreSQL | `postgres:17.12-bookworm` | `POSTGRES_PORT`, padrão 5433. |
| Keycloak | `quay.io/keycloak/keycloak:26.8.2` | `KEYCLOAK_PORT`, padrão 8180. |
| Kafka | `apache/kafka:4.2.2` | `KAFKA_PORT`, padrão 9092. |
| Provisionamento Kafka | `boleto-payment-lab/kafka-admin:local` | Execução única, sem porta publicada. |
| Kafbat UI | `ghcr.io/kafbat/kafka-ui:v1.5.1` | Perfil opcional `kafka-ui`, `KAFKA_UI_PORT` (8085). |
| Jaeger | `cr.jaegertracing.io/jaegertracing/jaeger:2.23.0` | UI em `JAEGER_PORT` (16686), OTLP/HTTP em `OTLP_PORT` (4318). |
| API (`api`) | `boleto-payment-lab/api:local` | Perfil opcional `app`, HTTP em `APP_PORT` (8080). |
| MCP analítico (`analytics-mcp`) | `boleto-payment-lab/analytics-mcp:local` | Perfil opcional `mcp`, `MCP_SERVER_PORT` (8090). |
| Alloy | `grafana/alloy:v1.22.0` | Perfil opcional `observability`, em `compose.alloy.yaml`. |
| DefectDojo (`defectdojo-*`) | `defectdojo/defectdojo-*:3.5.400` e `valkey/valkey:9.1.2-alpine` | Perfil opcional `defectdojo`, em `compose.defectdojo.yaml`, `DD_PORT` (8088). |

As imagens construídas no repositório usam o prefixo `boleto-payment-lab/`.
As imagens de terceiros mantêm o nome oficial.

A API em contêiner conecta-se aos serviços pelo nome da rede Compose e publica
HTTP somente em loopback.
Para aceitar tokens solicitados pelo Postman no host, siga
[Iniciar a API em contêiner](../inicio/executar.md#iniciar-a-api-em-contêiner).
O [perfil MCP](./mcp-analytics.md#executar-localmente) usa a role leitora
no PostgreSQL e tem configuração própria de issuer e JWKS.

O Kafka usa KRaft com um único nó e uma rede dedicada. Os listeners de
aplicação usam SCRAM sobre TLS. PostgreSQL, Kafka e Keycloak usam
volumes nomeados. O Jaeger usa armazenamento em memória.

O Kafbat UI usa `kafka:29092` na rede dedicada. Após o login, a UI dá acesso
aos metadados do tópico e grupo autorizados. Veja o
[guia de segurança do Kafka](./kafka-seguro.md) para geração de credenciais,
provisionamento e operação.

## Arquivos e perfis

O Compose exige as variáveis obrigatórias de todos os arquivos carregados,
mesmo com o perfil desligado. Por isso, os recursos que dependem de segredos
ficam em arquivos opcionais. Escolha os arquivos uma única vez no `.env`:

```dotenv
COMPOSE_PATH_SEPARATOR=,
COMPOSE_FILE=compose.yaml,compose.alloy.yaml,compose.defectdojo.yaml
```

| Arquivo | O que acrescenta |
| --- | --- |
| `compose.yaml` | Núcleo e os perfis `app`, `mcp` e `kafka-ui`. |
| `compose.alloy.yaml` | Alloy, no perfil `observability`. |
| `compose.database-observability.yaml` | Coleta do PostgreSQL pelo mesmo Alloy. Requer `compose.alloy.yaml`. |
| `compose.loki.yaml` | Envio dos logs filtrados da API ao Loki pelo mesmo Alloy. Requer `compose.alloy.yaml`. |
| `compose.tempo.yaml` | Envio de traces ao Tempo pelo mesmo Alloy. Requer `compose.alloy.yaml`. |
| `compose.defectdojo.yaml` | DefectDojo, no perfil `defectdojo`. |

Depois disso, os comandos dispensam `-f`:

```powershell
docker compose up -d
docker compose --profile app --profile observability up -d --build
docker compose --profile '*' stop
```

Todos os perfis juntos ficam perto de 4 GB de memória. Ligue só o necessário.

## Bancos e persistência

O servidor PostgreSQL 17 guarda dois bancos isolados:

| Banco | Usuário | Conteúdo |
| --- | --- | --- |
| `boleto_lab` | `POSTGRES_USER`; `boleto_mcp_reader` lê somente as views | Esquemas `public` e `analytics`. |
| `defectdojo` | `defectdojo`, sem superusuário | Achados e triagem. |

O serviço `defectdojo-db-init` cria o banco e o usuário do DefectDojo, inclusive
em volumes que já existiam. Reiniciar o PostgreSQL interrompe a API e o
DefectDojo.

| Volume | Dados |
| --- | --- |
| `boleto-payment-lab_postgres-data` | Os dois bancos. |
| `boleto-payment-lab_keycloak-data` | Realm, usuários e clientes. |
| `boleto-payment-lab_kafka-data` | Tópicos, offsets e metadados KRaft. |
| `boleto-payment-lab_alloy-data` | WAL e posições de leitura do Alloy. |
| `boleto-payment-lab_defectdojo_media` e `boleto-payment-lab_defectdojo_valkey` | Arquivos e fila do DefectDojo. |

`docker compose down` mantém os volumes. A opção `-v` **apaga todos os dados**.

Quem usava o projeto `samplemicroservice` precisa copiar os volumes antigos para
os novos, com os contêineres parados. O DefectDojo usava PostgreSQL 18 e exige
`pg_dump` e restauração. As decisões e os riscos estão na
[especificação](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/docker-stack.md).

## Implantação por rede e perfil

```mermaid
flowchart LR
  accTitle: Implantação do Compose local
  accDescr: A API em contêiner participa das redes padrão e Kafka. O MCP, o Alloy e o DefectDojo usam a rede padrão. O DefectDojo usa um banco próprio no mesmo PostgreSQL. O provisionador e a UI se conectam somente à rede Kafka.
  Host["API no host<br/>Alternativa ao perfil app"]
  App["API em contêiner<br/>Perfil app · ambas as redes"]
  subgraph Default["Rede padrão"]
    DB[("PostgreSQL · 5432")]
    IdP["Keycloak · 8080"]
    Trace["Jaeger · OTLP 4318"]
    MCP["MCP analítico · 8090<br/>Perfil mcp"]
    Alloy["Alloy<br/>Perfil observability"]
    Dojo["DefectDojo · 8088<br/>Perfil defectdojo"]
  end
  subgraph KafkaNet["Rede kafka"]
    Kafka["Kafka em KRaft"]
    Provision["Provisionador · execução única"]
    UI["Kafbat UI<br/>Perfil kafka-ui"]
  end
  App -->|"JDBC"| DB
  App -->|"JWKS"| IdP
  App -.->|"OTLP/HTTP"| Trace
  MCP -->|"JDBC de leitura"| DB
  MCP -->|"JWKS"| IdP
  Alloy -->|"Métricas"| App
  Alloy -->|"OAuth2 e métricas"| IdP
  Alloy -.->|"Overlay de banco"| DB
  Dojo -->|"Banco defectdojo"| DB
  Host -->|"HOST"| Kafka
  App -->|"INTERNAL"| Kafka
  Provision -->|"ADMIN"| Kafka
  UI -->|"INTERNAL"| Kafka
```

As ligações mostram comunicação. A relação de inicialização no
`compose.yaml` exige broker saudável para executar o provisionador. A API
em contêiner e o Kafbat UI aguardam a conclusão do provisionador. A tabela
acima registra as portas publicadas em loopback, incluindo as conexões
da API no host ao PostgreSQL, Keycloak e Jaeger.

Os listeners Kafka `HOST` (9092 por padrão) e `INTERNAL` (29092) usam
SASL_SSL. O provisionador usa mTLS no listener `ADMIN` (29095).
Consulte a [matriz de listeners](./kafka-seguro.md) para os detalhes.

O perfil opcional `mcp` usa o Keycloak do Compose base. Veja como
[conectar um aplicativo ou agente](./mcp-analytics.md#clientes-mcp).

## Configuração local

Mantenha as variáveis `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`
e `POSTGRES_PORT` em `.env`. Antes do primeiro boot do Keycloak, defina
`KC_BOOTSTRAP_ADMIN_USERNAME` e `KC_BOOTSTRAP_ADMIN_PASSWORD` nesse arquivo.
O Keycloak importa o realm de `infra/keycloak/boleto-lab-realm.json`.

Se mudar uma porta, ajuste também o cliente correspondente:

| Aplicação | O que ajustar |
| --- | --- |
| PostgreSQL | A URL JDBC em `application-local.yaml` deve usar a porta, o banco e as credenciais existentes. |
| Keycloak | `BPL_OIDC_ISSUER`; ajuste `BPL_OIDC_JWKS` se usar um endereço separado. |
| Kafka | `BPL_KAFKA_BOOTSTRAP`. |
| Jaeger | `BPL_OTLP_ENDPOINT` com o caminho `/v1/traces`. |

## Checagem e diagnóstico

```powershell
python infra/kafka/generate-local.py
docker compose config --quiet
docker compose up -d
docker compose ps
docker compose ps -a kafka kafka-provision
docker compose logs --tail 60 kafka
```

Use a forma silenciosa de `docker compose config` para evitar imprimir
variáveis resolvidas. O status do contêiner e a prontidão da API verificam
camadas diferentes. Para o Keycloak, confira o documento de descoberta em
`/realms/boleto-lab/.well-known/openid-configuration`. O primeiro boot pode
levar alguns minutos.

O Kafka deve ficar `healthy` e `kafka-provision` deve aparecer como
`Exited (0)`. API em contêiner e Kafka UI dependem dessa conclusão.
Para o Jaeger, siga [Logs, métricas e traces](./observabilidade.md)
para conferir a ingestão e a consulta pelo ID do trace.

Alterar variáveis de bootstrap em `.env` não redefine usuários ou senhas
de um volume já inicializado. Ao diagnosticar inicialização, preserve os
volumes e use as credenciais efetivas do banco e do realm.
