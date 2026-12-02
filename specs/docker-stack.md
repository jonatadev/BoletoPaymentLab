# Single local Docker stack

Status: Approved for implementation on 2026-12-02.

## Traceability

- RES-BPL-003: the application and its delivery flow are unchanged.
- RES-BPL-004: record scope and acceptance criteria before implementation.

## Problem

The local environment was split into two Compose projects and ad hoc
containers. It ran PostgreSQL three times, Keycloak twice and Alloy twice.
The main project name came from the checkout directory. Overlays had to be
repeated on every command, and omitting one recreated PostgreSQL with other
settings.

## Decisions

1. One Compose project, `boleto-payment-lab`, contains every local service.
   Each process keeps its own container.
2. One PostgreSQL 17.12 server holds two databases. `boleto_lab` belongs to the
   application. `defectdojo` belongs to a role without superuser rights, and
   `PUBLIC` cannot connect to it.
3. `docker compose up -d` starts PostgreSQL, Keycloak, Kafka with its
   provisioner, and Jaeger. The profiles `app`, `mcp`, `kafka-ui`,
   `observability` and `defectdojo` add the rest.
4. Optional features with required secrets stay in overlay files. Compose
   resolves required variables even for inactive profiles, so a single file
   would demand every secret from every developer. `COMPOSE_FILE` in the
   ignored `.env` selects the overlays once.
5. One Alloy container loads a directory. Each overlay mounts its own file.
   Database Observability remains a separate overlay because its ingestion can
   incur charges.
6. Locally built images are `boleto-payment-lab/api`,
   `boleto-payment-lab/analytics-mcp` and `boleto-payment-lab/kafka-admin`, with
   the `local` tag. Third-party images keep their official names.
7. Containers and volumes have no fixed names. The Kafka verification script
   relies on the project name to isolate its data.
8. PostgreSQL integration tests use the same image as the stack.

## Risks

- PostgreSQL is a shared point of failure: a restart interrupts the
  application and DefectDojo.
- PostgreSQL does not guarantee that a version 18 dump restores into version 17.
  Rehearse the restore on a disposable server and compare the row counts.
- Running every profile approaches the 4 GB limit used on the reference machine.
- Renaming the project creates new volumes. Copy the data while the containers
  are stopped and keep the previous volumes until the result is accepted.

## Acceptance scenarios

| ID | Scenario |
| --- | --- |
| DS1 | Compose accepts the base file and each overlay with its settings. The DefectDojo overlay fails without its secrets. |
| DS2 | `docker compose up -d` starts only the core services, with one PostgreSQL and one Keycloak. |
| DS3 | Application row counts, the Keycloak realm and the Kafka cluster ID match before and after the migration, and persist after `down` and `up`. |
| DS4 | DefectDojo keeps its findings and triage. Stopping it leaves PostgreSQL running. |
| DS5 | The `defectdojo` role cannot read application tables, and `boleto_mcp_reader` cannot connect to `defectdojo`. |
| DS6 | One Alloy container collects API, Keycloak and database telemetry with the existing `job` and `instance` labels. |

## Excluded

Moving Keycloak from its embedded database to PostgreSQL, persisting Jaeger
traces and optimizing image build caches.
