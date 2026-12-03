# Boleto Payment Lab

[![CI](https://github.com/jonatadev/BoletoPaymentLab/actions/workflows/coverage.yaml/badge.svg?branch=main)](https://github.com/jonatadev/BoletoPaymentLab/actions/workflows/coverage.yaml)
[![Codecov](https://codecov.io/gh/jonatadev/BoletoPaymentLab/branch/main/graph/badge.svg)](https://codecov.io/gh/jonatadev/BoletoPaymentLab)
![Java](https://img.shields.io/badge/Java-25-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.x-6DB33F)

Local educational lab for synthetic boleto records. The
[MVP specification](specs/usecases/UC-BPL-001-emitir-boleto.md) is under
review. The first implementation provides local issuance, lookup and
on-demand educational PDF rendering.

## REST API contract and Swagger UI

The generated [OpenAPI 3.0.4 contract](docs-site/static/openapi/boleto-payment-lab-v1.yaml)
describes the REST endpoints and operation scopes. For local development,
set `BPL_OPENAPI_ENABLED=true` in the application process and open
`/swagger-ui/index.html`. The JSON description is at `/v3/api-docs`.
Both are disabled by default. Obtain a service token outside the browser
and paste only the access token into the **bearerJwt** authorization field.

Regenerate the published contract from the repository root:

```powershell
.\gradlew.bat :test --tests '*OpenApiContractTests' -PregenerateOpenApi=true
```

The normal test task compares the generated contract with the published YAML.

## Technical documentation portal

The [Docusaurus portal](docs-site/README.md) documents the API, architecture,
operations and decisions in Brazilian Portuguese. With Node.js 22 or newer,
run `npm --prefix docs-site ci` and `npm --prefix docs-site start`.
Use `npm --prefix docs-site run build` to generate the static site.
After the first successful GitHub Pages deployment, it is available at
[jonatadev.github.io/BoletoPaymentLab](https://jonatadev.github.io/BoletoPaymentLab/).

## Optional PostgreSQL analytics MCP server

The independent `boleto-analytics-mcp` module provides authenticated,
read-only aggregate queries over PostgreSQL using MCP Streamable HTTP. It is
not part of the main API runtime. Setup, security boundaries and local commands
are documented in the [MCP analytics portal page](https://jonatadev.github.io/BoletoPaymentLab/docs/operacao/mcp-analytics/).

## Start PostgreSQL

1. From the project root in PowerShell, copy the development example once.
   Keep an existing `.env` and edit its values directly.

   ```powershell
   Copy-Item .env.example .env
   ```

   Set `POSTGRES_PORT=5434` to match the local Spring profile.

2. Set `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` and, if the
   default host port is occupied, `POSTGRES_PORT` in `.env`. Use local
   development values. Git ignores `.env`.
3. Validate, start and inspect the service.

   ```powershell
   docker compose config --quiet
   docker compose up -d postgres
   docker compose ps postgres
   ```

PostgreSQL listens on host loopback only. The named volume persists data
between restarts. The image uses the configured database and credentials
when initializing an empty volume. Changing `.env` later requires updating
the existing PostgreSQL database or role separately.

## Run Spring Boot from IntelliJ

1. Import the root Gradle project using the Wrapper and configure a JDK 25
   toolchain.
2. Create a Spring Boot or Application run configuration for
   `org.example.samplemicroservice.BoletoPaymentLabApplication` with JDK 25.
3. If `src/main/resources/application-local.yaml` is absent, copy
   `src/main/resources/application-local.example.yaml` to that path. Git
   ignores the local copy. Its JDBC URL uses host port 5434 and database
   `boleto_lab`. Adjust the URL locally if your Compose settings differ.
4. Set program argument `--spring.profiles.active=local` and provide the
   following variables if the local file uses placeholders. Use credentials
   that work in the existing PostgreSQL volume.

   | Variable | Example using the development defaults |
   | --- | --- |
   | `BPL_DB_USERNAME` | Value of `POSTGRES_USER` for a newly initialized volume |
   | `BPL_DB_PASSWORD` | Value of `POSTGRES_PASSWORD` |

5. Start the configuration after Compose reports PostgreSQL healthy.

Compose reads `.env` for interpolation. IntelliJ needs the Spring variables
in its run configuration. The local profile binds HTTP to loopback and
enables Flyway with `classpath:db/migration`. The API expects PostgreSQL.

## Start the local platform

Keep the existing PostgreSQL settings. In the ignored `.env`, set
`KC_BOOTSTRAP_ADMIN_USERNAME` and `KC_BOOTSTRAP_ADMIN_PASSWORD` before the first
Keycloak boot. Use a new local development credential. A Keycloak volume
retains its realm and initial administration settings.

```powershell
python infra/kafka/generate-local.py
docker compose config --quiet
docker compose up -d
docker compose ps
```

The default loopback endpoints are PostgreSQL on the configured port,
Keycloak on 8180, Kafka on 9092, Kafbat UI on 8085, Jaeger UI on 16686
and OTLP/HTTP on 4318.
Kafka is a single-node KRaft development broker. Keycloak imports the
`boleto-lab` realm from `infra/keycloak`. PostgreSQL, Kafka and Keycloak
have separate named volumes. Jaeger stores traces in memory.
All services belong to the Compose project `boleto-payment-lab` and share one
PostgreSQL server. `docker compose up -d` starts only the core services. The
profiles `app`, `mcp`, `kafka-ui`, `observability` and `defectdojo` add the
others. `COMPOSE_FILE` in `.env` selects the optional overlay files, so the
commands do not need `-f`. See the [stack specification](specs/docker-stack.md).
Run `docker compose --profile kafka-ui up -d` to enable the optional
authenticated metadata UI at `http://127.0.0.1:8085`. The generated login
configuration is under `.kafka-secrets/local/ui/`.
Kafka clients use SCRAM-SHA-512 over TLS. KRaft and provisioning use mTLS.
See [Kafka operations](docs-site/docs/operacao/kafka-seguro.md) and
[security acceptance scenarios](specs/kafka-security.md).
To confirm the realm import, open
`http://127.0.0.1:8180/realms/boleto-lab/.well-known/openid-configuration`.
The first Keycloak startup can take several minutes on a cold Docker host.
For REST tokens obtained from the host, running the API in Docker requires
the host issuer and the container-network JWKS URL. See
[the container startup example](docs-site/docs/inicio/executar.md#iniciar-a-api-em-contêiner).

Use `--spring.profiles.active=local,platform` in IntelliJ for Kafka and OTLP.
Set `SPRING_CONFIG_IMPORT=file:./.kafka-secrets/local/app/spring.yaml` for
the generated Kafka credentials. Set `BPL_KAFKA_CA` if the CA lives
outside the default local path.
Override `BPL_OIDC_ISSUER`, `BPL_KAFKA_BOOTSTRAP` and `BPL_OTLP_ENDPOINT` if
their host ports differ from the defaults. For local-only API work, the
`local` profile keeps writing to the outbox and leaves delivery disabled.
Use `BPL_EVENTS_ENABLED` and `BPL_OTLP_ENABLED` to override either profile.

### Get an access token

Sign in to the Keycloak administration console at
`http://127.0.0.1:8180/admin/`. In the `boleto-lab` realm, open the
Credentials tab of each client used below and copy its generated secret into
Postman's local variable value. Use client credentials against
`http://127.0.0.1:8180/realms/boleto-lab/protocol/openid-connect/token`.
The resource server validates RS256 signatures, issuer, expiry and audience
`boleto-api`. It uses the issuer's JWKS endpoint with bounded timeouts.

| Client | Granted scopes |
| --- | --- |
| `boleto-issuer` | `boletos:issue`, `boletos:read` |
| `boleto-reader` | `boletos:read`, `boletos:list` |
| `boleto-operator` | `boletos:pay`, `boletos:cancel`, `boletos:audit` |
| `boleto-metrics` | `ops:metrics` |

Keep the client secrets and generated tokens in local Postman values. The
exported environment has empty values for these fields.

## Use the REST API

| Method | Path | Result |
| --- | --- | --- |
| POST | `/api/v1/boletos` | `boletos:issue`. Returns 201 with Location, 200 on replay, or 409 on key conflict. |
| GET | `/api/v1/boletos/{id}` | `boletos:read`. Retrieve the boleto as JSON. |
| GET | `/api/v1/boletos/{id}/pdf` | `boletos:read`. Render the educational PDF on demand. |
| POST | `/api/v1/boletos/pdf` | `boletos:issue`. Render a marked Banco do Brasil specimen from fictional data, without storing it. |
| GET | `/api/v1/boletos` | `boletos:list`. Filter and paginate. |
| POST | `/api/v1/boletos/{id}/payments` | `boletos:pay`. Simulate payment. |
| POST | `/api/v1/boletos/{id}/cancellations` | `boletos:cancel`. Cancel an issued boleto. |
| GET | `/api/v1/boletos/{id}/history` | `boletos:audit`. Inspect the ordered audit records. |

A temporary 409 includes `OPERATION_IN_PROGRESS` and `Retry-After: 1`.
A committed payload mismatch returns `IDEMPOTENCY_CONFLICT`. See the
[issuance use case](specs/usecases/UC-BPL-001-emitir-boleto.md) for examples.
The [lifecycle use case](specs/usecases/UC-BPL-002-boleto-lifecycle.md)
defines terminal states and filters. For example,
`?customerId=customer-demo-001&status=EMITIDO&page=0&size=20&sort=issuedAt,desc`.

## Import the Postman requests

1. In Postman, import both JSON files in [postman/](postman/) and select the
   **Boleto Payment Lab Local** environment.
2. Set the client secrets locally and run the matching **Get token** requests.
   Confirm `baseUrl` matches the local Spring port. Run the first issuance
   before its replays, lookup and PDF
   download. The request generates a fresh key and future due date and saves
   the UUID on success. Run the replays before starting another issuance.
3. Run the invalid amount, invalid due date and nonexistent lookup examples
   independently.
4. Run payment or cancellation on an issued boleto. Issue a fresh boleto to
   test the other terminal transition. The history request requires the
   operator client token.
5. Run **Render bank slip specimen** with the issuer token and use **Save
   Response** to open the PDF. It needs no issued boleto.

## Observe local requests

`/actuator/health`, `/actuator/health/liveness` and
`/actuator/health/readiness` publish status only on loopback. Readiness
includes PostgreSQL. Access to `/actuator/metrics` and individual meters
requires `ops:metrics`. Administrative Actuator endpoints are disabled.

With the platform profile active, copy `X-Trace-Id` from a boleto response.
Open `http://127.0.0.1:16686/trace/<trace-id>` after export, or find
`BoletoPaymentLab` in the Jaeger search screen. Search the JSON application
logs for the same `traceId`; `spanId` identifies the particular operation.
`BPL_TRACE_SAMPLE` defaults to 1.0 for the local lab. Set a lower value
explicitly when preparing a shared deployment. The asynchronous OTLP
exporter has bounded timeouts and may drop telemetry during an outage.

## Delivery and migrations

V1 remains intact. V2 adds lifecycle columns and query indexes. Existing
records retain their UUID and due date, start in EMITIDO, and receive the
migration timestamp as their recorded issuance time. Expired rows become
VENCIDO on access or in bounded reconciliation. V3 adds audit and outbox
tables. V4 adds consumer receipts. V5 enforces the shared event ID, boleto ID
and aggregate version between audit and outbox. Existing issuance history is unavailable.
Spring Boot loads shared migrations from `db/migration` and selects the
database-specific directory under `db/vendor/{vendor}`. Remove any older
`spring.flyway.locations` override that only lists the shared directory, or
include both locations. H2 foundation startup uses the shared migrations.
There is no manual data migration for this release.

## Run the application image

The application identity is `BoletoPaymentLab`. Docker repositories require
lowercase names, so its local image is `boleto-payment-lab/api:local`.
The application service is opt-in and starts with the platform dependencies.

```powershell
docker compose --profile app build api
docker compose --profile app up -d api
docker compose --profile app ps api
```

The publisher claims at most one row per transaction with SKIP LOCKED,
sends with bounded timeouts and marks it published only after Kafka confirms.
Broker outages leave committed changes and events in PostgreSQL.
Retry uses exponential backoff with jitter capped at one minute.
This is at-least-once delivery. A crash between Kafka acknowledgement and
the database commit can replay a message. Consumers should deduplicate by
`eventId`; the educational consumer demonstrates this with a unique
PostgreSQL receipt. The broker and OIDC deployment are local development
services. Audit, outbox and receipt retention is intentionally manual for
this release.

## Run tests

On Windows, GNU Make provides concise verification commands. Run them from
the repository root with Java 25, Node.js 22 or newer, and project dependencies
installed. Integration tests also require Docker and the existing integration
test prerequisites described below.

```powershell
make help
make fmt-check
make test
make test-one TEST='*OpenApiContractTests'
make verify-fast
make integration
make docs-check
make security-check
make verify
```

`make test` runs the API and analytics MCP unit test tasks. `test-one` selects
an API test using a Gradle test filter. `verify` includes both integration and
documentation checks. The Make targets currently support Windows PowerShell;
the Gradle and npm commands below remain available on other platforms.

Each task writes its latest stdout and stderr to `.make-logs/`, which Git
ignores. Failures show a short diagnostic excerpt and log paths; use
`make test VERBOSE=1` to print the full output. Treat local logs as potentially
sensitive, and avoid sharing them without review. Make reports a nonzero exit
code when a task fails. It does not format files or start Docker for you.

Check Java formatting with `./gradlew spotlessCheck` or fix it with
`./gradlew spotlessApply`. On Windows, use `.\gradlew.bat`. Gradle `check`
also verifies formatting for the API and MCP. See the
[formatting and IntelliJ IDEA guide](docs-site/docs/inicio/cobertura.md#formatação-java).

Run `./gradlew test` (or `gradlew.bat test` on Windows). Run
`./gradlew integrationTest` with Docker to exercise PostgreSQL and Kafka.
The integration suite creates isolated databases and uses an isolated
Kafka container by default. Set `BPL_IT_JAEGER_QUERY` to verify trace lookup
and `BPL_IT_JAEGER_OTLP` if the collector uses a non-default port.

Run `python infra/kafka/verify-local.py --mode migration` to exercise Kafka
security and a populated-volume migration in an isolated Compose project.
Use `--mode fresh --port 19093` for a new volume. To run
`BoletoEventsPostgresTests` against the isolated secure Kafka, set
`BPL_IT_SECURE_KAFKA_BOOTSTRAP`, `SPRING_CONFIG_IMPORT` and `BPL_KAFKA_CA`
to its published endpoint and generated application files.

## Scan for secrets

Install pre-commit, then enable the repository's hooks from the project root.
The Gitleaks hook installs the pinned version through pre-commit and scans the
Git index. Run it manually after preparing the staged changes.

```powershell
pre-commit install
pre-commit run gitleaks
```

With the standalone Gitleaks CLI (v8.30.1), run either of the following scans.
The staged scan also works before the first commit. For the history scan, use
the target branch of your pull request in place of `origin/main` if needed.

```powershell
gitleaks git --pre-commit --staged --redact=100 .
gitleaks git --redact=100 --log-opts="--full-history --diff-merges=first-parent origin/main..HEAD" .
```

The staged scan examines staged changes. Before staging, use `gitleaks dir`
against a candidate file or directory, for example
`gitleaks dir --redact=100 specs`. Directory scans can read ignored files,
so scope them to content intended for version control.

GitHub Actions scans PR commits with the MIT-licensed Gitleaks CLI container.
The workflow uses the default detection rules and redacts findings in logs.
A scan failure needs review before committing or merging.

## Security & Configuration

### Dependency vulnerability scanning

OWASP Dependency-Check analyzes the resolved Gradle dependencies of the API
and analytics MCP, including test dependencies, using known vulnerability data.
Run `make security-check` on Windows or
`./gradlew dependencyCheckAggregate -Dorg.gradle.jvmargs=-Xmx2g --rerun-tasks` on other
platforms. The scan requires sufficient memory for a 2 GiB Gradle heap.
Reports are written to
`build/reports/dependency-check/` as HTML, JSON and XML. Review findings and their
applicability; a match is not proof of exploitability, and missing findings do
not guarantee safety. This scan does not cover npm dependencies or images.

An NVD API key is strongly recommended for updates. Request one from
<https://nvd.nist.gov/developers/request-an-api-key> and provide it through the
`NVD_API_KEY` environment variable; never commit or print it. On Windows,
`make security-check` also reads it from the ignored `.env` file. For GitHub
Actions, add a repository secret with that name. Without a key, updates may take
longer or fail due to rate limits. A failed or timed-out scan is not a clean
report.

The security workflow runs weekly and on manual dispatch, not on pull requests
or pushes. Run `make security-check` when adding or updating a dependency, or
start the workflow with `gh workflow run dependency-check.yml --ref <branch>`.
Findings are initially informational; analysis errors still fail the job. The
workflow uploads generated reports even if the scan fails.
Do not add broad suppressions; review any false-positive suppression
individually. The NVD database is cached locally by Dependency-Check; the
initial download requires internet access and can take considerable time.

### Triage findings in a local DefectDojo

The open source edition of [DefectDojo](https://docs.defectdojo.com/) can keep
the history and triage of these findings. It runs only on your machine, and CI
does not send data to it. See the
[specification](specs/defectdojo-local.md) for decisions and limits.

1. Set the `DD_*` variables from `.env.example` in the ignored `.env` file. Use
   unique random values with letters and digits. Add `compose.defectdojo.yaml`
   to `COMPOSE_FILE` in the same file.
2. Run `make defectdojo-up`. The first start downloads the images and prepares
   the database, which can take several minutes. DefectDojo recommends 8 GB of
   memory for a server; with less, stop other containers first.
3. Sign in at <http://127.0.0.1:8088> with `DD_ADMIN_USER` and
   `DD_ADMIN_PASSWORD`. Create an API v2 key from the user menu and set it as
   `DEFECTDOJO_API_TOKEN` in `.env`.
4. Run `make security-check`, then `make defectdojo-import`.
5. Run `make defectdojo-down` when finished. It stops only DefectDojo. Findings
   remain in the `defectdojo` database of the shared PostgreSQL server.

To import a report produced by CI, download the `dependency-check-reports`
artifact of the workflow run and pass its XML file:

```powershell
gh run download <run-id> -n dependency-check-reports -D build/ci-report
make defectdojo-import REPORT=build/ci-report/dependency-check-report.xml
```

Each import updates the same DefectDojo test: new findings are opened, and
findings absent from the report are closed. Import the most recent complete
report. Changing `DD_ADMIN_PASSWORD` or `DD_DATABASE_PASSWORD` after the first
start does not change the stored credentials.

Copy `.env.example` to the ignored `.env` file and set values only for the
local environment. PostgreSQL variables are required by Compose. Before the
first Keycloak boot, set `KC_BOOTSTRAP_ADMIN_USERNAME` and
`KC_BOOTSTRAP_ADMIN_PASSWORD` to unique local values; Compose fails fast when
either is absent. Existing Keycloak volumes retain their initialized account,
so changing those variables later does not rotate an existing credential.

Keep `.env`, `application-local.yaml`, IDE workspace files, client secrets,
tokens and private keys outside Git. The application configuration accepts
database and platform settings through environment variables. Production
deployments must supply sensitive values through the platform secret manager
or an equivalent controlled mechanism, not through repository files.

Run `./gradlew check jacocoTestReport` before submitting a change. GitHub
Actions uploads coverage only when the repository is connected to Codecov and
the `CODECOV_TOKEN` GitHub Actions secret is configured. Fork pull requests
never receive that secret. Rotate a credential immediately if it is exposed
outside the approved secret store, then update the affected local or platform
configuration.

## Optional Grafana Cloud metrics, logs and traces

![Application Overview dashboard with application status, JVM memory, CPU, HTTP throughput, 5xx error ratio, and p95 latency](observability/docs/images/grafana-application-overview.png)

*Grafana Cloud Application Overview showing runtime and HTTP metrics from a
local Boleto Payment Lab run.*

The dashboard JSON and PromQL queries are versioned in
[Observability as Code](observability/README.md).

Use the [Alloy setup guide](docs-site/docs/operacao/observabilidade.md#conectar-o-compose-ao-grafana-cloud)
to enable authenticated Prometheus scraping and remote write with the additional
Compose file and the `observability` profile. The default stack runs
independently of the collector.

For application logs, add `compose.loki.yaml`. See
[log filtering and navigation between signals](docs-site/docs/operacao/observabilidade.md#enviar-os-logs-da-api-ao-loki).

For trace fan-out, add `compose.tempo.yaml` after the Alloy overlay in
`COMPOSE_FILE`. See
[Jaeger and Tempo setup and Kafka trace verification](docs-site/docs/operacao/observabilidade.md#enviar-o-mesmo-trace-ao-jaeger-e-ao-tempo).
