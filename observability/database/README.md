# PostgreSQL Database Observability

Use the Grafana Cloud setup wizard with **Manual configuration** and
**Standalone Alloy**. The Compose overlay adds the database pipeline to the
stack's Alloy container. It connects to `postgres:5432`, scrapes
query metrics, and uses Loki for query details. This local connection uses
the lab's existing cleartext PostgreSQL network. Use TLS for deployments
outside the local lab.

## Prepare the database

The overlay preloads `pg_stat_statements` and enables query tracking. Starting
PostgreSQL with the overlay recreates its container and reuses its named volume.
Keep the overlay in `COMPOSE_FILE`, in the ignored `.env`, to retain these
settings on subsequent starts:

```dotenv
COMPOSE_PATH_SEPARATOR=,
COMPOSE_FILE=compose.yaml,compose.alloy.yaml,compose.database-observability.yaml
```

```powershell
docker compose up -d --no-deps --wait postgres
```

In the application database, as a database administrator, create the extension
and the dedicated login once. Set the login password interactively with
`\password bpl_db_observer` in psql and store the same URL-safe password in
the ignored `.env` as `BPL_DB_OBSERVER_PASSWORD`. Use a randomly generated
hexadecimal value.

```sql
CREATE EXTENSION IF NOT EXISTS pg_stat_statements;
CREATE ROLE bpl_db_observer LOGIN;
GRANT pg_monitor TO bpl_db_observer;
ALTER ROLE bpl_db_observer SET pg_stat_statements.track = 'none';
```

The lab collector uses query statistics, normalized query details and
redacted query samples for wait events. The `schema_details` collector
reads PostgreSQL system catalogs and sends table metadata to Loki.
This includes column names, types and defaults, indexes, and foreign keys.
Keep secrets out of database definitions, including column defaults.
Explain plans are disabled. The observer uses `pg_monitor` and
needs neither `pg_read_all_data` nor `SELECT` on business tables.

PostgreSQL writes logs to a dedicated volume with daily rotation. Alloy
mounts this volume read-only and feeds the PostgreSQL logs into the global
error counter. The pipeline keeps raw server logs local. Per-query error
processing is disabled and SQL statements on ordinary errors are suppressed.

## Enable Grafana Cloud ingestion

Copy the Loki details from the stack into the ignored `.env`:

| Variable | Value |
| --- | --- |
| `GRAFANA_CLOUD_LOKI_HOST` | Loki write hostname without a scheme or path |
| `GRAFANA_CLOUD_LOKI_USER` | Loki instance ID from the stack |
| `GRAFANA_CLOUD_LOGS_TOKEN` | Stack-scoped Cloud Access Policy token with `logs:write` |

The collector also uses the existing `GRAFANA_CLOUD_PROM_HOST`,
`GRAFANA_CLOUD_PROM_USER`, and `GRAFANA_CLOUD_METRICS_TOKEN`. Set all
credentials before starting the collector. The server also hosts the
`defectdojo` database; `include_databases` limits query details and schema
metadata to the application database.

```powershell
docker compose --profile observability up -d --no-deps alloy
docker compose --profile observability ps alloy
```

Verify `up{job="integrations/db-o11y"}` in Grafana Explore and check
**Database Observability > Configuration > Telemetry status**. The feature
can incur database host-hour charges when telemetry is ingested.

In **Database Observability > Queries overview**, check **Tables** with the lab
database selected and a time range that covers a schema collection cycle.

## PostgreSQL overview dashboard

The [PostgreSQL Overview dashboard](../grafana/dashboards/postgres-overview.json)
uses the existing Prometheus job `integrations/db-o11y`. Activity panels
filter `datname` to `boleto_lab`. The settings and connectivity panels apply to
the full PostgreSQL instance.

| Panel | Series | Labels used |
| --- | --- | --- |
| Status | `pg_up` | `instance` |
| Connection limit | `pg_settings_max_connections` | `instance` |
| Shared buffer capacity | `pg_settings_shared_buffers_bytes` | `instance` |
| Client sessions and lock waits | `pg_stat_activity_count` | `instance`, `datname`, `backend_type`, `state`, `wait_event_type` |
| Idle transactions | `pg_stat_activity_count` | `instance`, `datname`, `state` |
| Oldest client transaction | `pg_stat_activity_max_tx_duration` | `instance`, `datname`, `backend_type` |

Cache occupancy, cache hit ratio, and commit and rollback rates require
additional metrics beyond those currently collected.

## Test errors and wait events

- From a TCP session in the local lab, run `SELECT 1 / 0;` to generate
  SQLSTATE `22012`. Repeat after the first Prometheus scrape to observe a
  positive rate in `database_observability_pg_errors_total`.
- Run `SELECT pg_sleep(24);` to hold an active wait longer than the sample
  interval. Confirm `Timeout / PgSleep` in `pg_stat_activity` from another
  session while the query is running, then check **Queries overview** for
  the wait event in the test time range.

[Self-managed PostgreSQL setup](https://grafana.com/docs/grafana-cloud/observe-and-act/monitor-infrastructure/database-observability/set-up/postgres/postgres/)
