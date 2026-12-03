# Observability as Code

This directory is the versioned observability configuration for BoletoPaymentLab.

## Contents

- `prometheus/` - PromQL query library for JVM, HTTP, HikariCP, Kafka, and business metrics.
- `grafana/dashboards/application-overview.json` - application health and runtime dashboard.
- `grafana/dashboards/business-metrics.json` - boleto and Outbox business dashboard.
- `grafana/dashboards/kafka-outbox.json` - Outbox backlog and application Kafka consumer dashboard.
- `grafana/dashboards/keycloak-overview.json` - Keycloak scrape status and token endpoint traffic, latency, and errors.
- `grafana/dashboards/postgres-overview.json` - PostgreSQL connectivity, sessions, cache configuration, lock waits, and open transactions.
- `alloy/config.alloy` - the existing Grafana Alloy scrape and remote-write configuration.
- `alloy/traces.alloy` - the optional OTLP pipeline for Jaeger and Tempo.
- `alloy/logs.alloy` - the optional pipeline that filters API logs and sends them to Loki.
- `docs/metrics.md` - metric inventory and label reference.

The dashboards use the Grafana variable `$datasource`. The application,
business, and Kafka dashboards query `job="boleto-payment-lab"`. The PostgreSQL dashboard
queries `job="integrations/db-o11y"` and filters activity to `datname="boleto_lab"`.
The Keycloak dashboard queries `job="keycloak"`.
See [Database Observability](database/README.md) for the Alloy configuration.

## Import dashboards into Grafana Cloud

1. Open Grafana Cloud and select **Connections > Data sources**.
2. Confirm that the Prometheus data source to use is available.
3. Open **Dashboards > New > Import**.
4. Upload `grafana/dashboards/application-overview.json`.
5. At import time, map the `$datasource` variable to the Prometheus data source.
6. Repeat for `grafana/dashboards/business-metrics.json`,
   `grafana/dashboards/kafka-outbox.json`,
   `grafana/dashboards/keycloak-overview.json`, and
   `grafana/dashboards/postgres-overview.json`.
7. Verify the dashboards use the stable UIDs:
   - `bpl-app-overview`
   - `bpl-business-metrics`
   - `bpl-kafka-outbox`
   - `bpl-keycloak-overview`
   - `bpl-postgres-overview`

The JSON files can be imported through Grafana provisioning or the Grafana API.
Do not embed stack IDs, passwords, client secrets, or metric tokens in the JSON.

## Configure Grafana Cloud Git Sync

When Git Sync is available for the Grafana organization:

1. Open **Administration > Provisioning > Git Sync**.
2. Configure read access to this repository or expose the dashboard JSON files
   through the repository integration.
3. Select `observability/grafana/dashboards` as the dashboard path.
4. Choose a dedicated Grafana folder for BoletoPaymentLab dashboards.
5. Enable the import mode that preserves the stable UIDs.
6. Configure the Prometheus data source by UID or name through the Grafana
   environment, rather than committing credentials or stack-specific values.

Git Sync should track JSON changes and not write generated data or secrets back
to the repository.

## Alloy

`observability/alloy/config.alloy` preserves the existing scrape and remote-write
behavior. The Docker Compose volume in `compose.alloy.yaml` points to this
versioned file. One Alloy container loads every file in `/etc/bpl-alloy`. The
Tempo overlay adds `traces.alloy`, the Loki overlay adds `logs.alloy` and the
Database Observability overlay adds `database.alloy`. Credentials continue to be supplied through environment
variables from `.env`, which is ignored by Git.

## Application logs

`logs.alloy` copies only allowlisted fields. The rules are in the
[specification](../specs/cloud-logs-traces.md). To add a field, change the `line`
expressions and check that it cannot hold personal data or credentials. In
Grafana, start with:

```logql
{job="boleto-payment-lab"} | json
```

## Validation

For PostgreSQL query statistics, see [Database Observability](database/README.md).

The scrape target can be checked with:

```promql
up{job="boleto-payment-lab"}
```

Before using a business panel, confirm the relevant series exists at
`/actuator/prometheus`. Counter families are registered lazily and may not
appear until their first occurrence.
