# Application logs and traces in Grafana Cloud

Status: APPROVED by the repository owner on 2026-12-03.

## Traceability

- RNF-BPL-003: the new path must not weaken application security.
- RNF-BPL-004 and [UC-BPL-002 S21](usecases/UC-BPL-002-boleto-lifecycle.md):
  JSON logs, correlated W3C traces and API success independent of exporters.

## Problem

Only application metrics reach Grafana Cloud. The Tempo pipeline exists in
`compose.tempo.yaml` but needs credentials. Application logs stay in the
container, so a metric cannot be followed to the log and trace of a request.

## Decisions

1. Traces use the existing pipeline. The cloud allowlist also keeps the
   low-cardinality span attributes `uri`, `method` and `status`. `uri` is the
   route template. The full URL stays out.
2. A new overlay, `compose.loki.yaml`, makes the API write the same ECS JSON to
   a file in a named volume. Alloy mounts the volume read-only. Console output
   is unchanged. Alloy gets no access to the Docker socket, which would grant
   control of the host.
3. Files rotate at 10 MB, with 50 MB in total.
4. Alloy rebuilds each line from an allowlist:

   | Origin of the line | Sent to Loki |
   | --- | --- |
   | Application loggers, `INFO` and above | `message` and the common fields |
   | Kafka and HikariCP loggers, `WARN` and above | `message` and the common fields |
   | Other loggers, `WARN` and above | Common fields, without `message` |
   | Everything else | Nothing |

   The common fields are `level`, `logger`, `traceId`, `spanId`, `method`,
   `route`, `status` and `errorType`. Exception messages and stack traces stay
   in the local log, because a library can quote submitted data in them.
5. Loki labels are `job`, `service_name` and `level`. Trace IDs stay in the line
   to avoid one stream per request.
6. Navigation uses the data sources provisioned by Grafana Cloud. The
   `traceId` in a log line opens the trace, and a trace opens its logs. The
   p95 by route panel links to the traces of the selected route and interval.
   The provisioned Prometheus data source is read-only and expects an exemplar
   label that Micrometer does not export, so exemplars are out of scope.
7. Logs and traces use separate tokens, limited to the stack and to
   `logs:write` and `traces:write`.

## Acceptance scenarios

| ID | Scenario |
| --- | --- |
| CLT-S01 | A synthetic issuance produces a trace in Tempo with the trace ID of the `X-Trace-Id` header. The same trace is in the local Jaeger. |
| CLT-S02 | The access log line of that request is in Loki with the same `traceId`, `method`, `route` and `status`. |
| CLT-S03 | Log to trace, trace to log and the route link in the dashboard open the matching data. |
| CLT-S04 | Customer identifiers, tax IDs, names, tokens, request bodies, exception messages and stack traces from synthetic requests are absent from Loki and Tempo. |
| CLT-S05 | The API answers requests while Alloy is stopped. Lines written meanwhile are sent after Alloy restarts. |

## Out of scope

Logs of the analytics MCP, Keycloak and Kafka, alert rules, exemplars and
production retention.
