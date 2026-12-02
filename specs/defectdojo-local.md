# Local DefectDojo for dependency findings

Status: Approved for implementation on 2026-12-02. Decision 2 was revised on the
same day by the [single Docker stack](docker-stack.md) specification.

## Traceability

- RES-BPL-003: the application and its delivery flow are unchanged.
- RES-BPL-004: record scope and acceptance criteria before implementation.

## Problem

OWASP Dependency-Check already runs in CI and through `make security-check`.
Its reports are standalone files, and the CI artifact expires after 14 days.
There is no place to record that a finding is a false positive, accepted or
fixed.

## Scope

Run the open source edition of DefectDojo on the developer machine, on demand,
and import the Dependency-Check report into it through a local command.

```text
make security-check ---+
                       +--> dependency-check-report.xml --> make defectdojo-import --> 127.0.0.1:8088
CI report artifact ----+
```

## Decisions

1. Dependency-Check also writes XML, the only format DefectDojo's
   `Dependency Check Scan` parser reads. HTML and JSON remain.
2. `compose.defectdojo.yaml` is an overlay of `compose.yaml`. DefectDojo uses its
   own database and role on the shared PostgreSQL 17 server, and its own media
   and Valkey volumes. It replaces the separate `bpl-defectdojo` project.
3. DefectDojo is pinned to 3.5.400 by image digest and pulled from Docker Hub.
   The vendor registry used by the upstream Compose file retains pull records
   for up to 13 months and may use them for commercial contact.
4. The only published port binds to `127.0.0.1`, 8088 by default. Port 8080
   belongs to the API.
5. Passwords and keys have no defaults. Compose fails when one is missing.
   The upstream file ships public default values.
6. Imports use `reimport-scan` against one product, engagement and test. New
   findings are opened, findings absent from the report are closed and existing
   triage is kept.
7. Findings stay informational. The CI failure threshold does not change.
8. GitHub Actions does not send data to DefectDojo: a hosted runner cannot
   reach a loopback address.

## Risks

- The import closes findings that are absent from the report, so a report from
  an incomplete scan or an older date changes the recorded state. The command
  prints the report date before sending it.
- DefectDojo documentation recommends 8 GB of memory for a production server.
  The local limits are lower and intended for one user and one project. The
  stack used about 770 MiB idle and 805 MiB right after an import on 2026-12-02.
  Peak use during an import was not measured.
- DefectDojo and the application share a PostgreSQL server, so a server restart
  interrupts both.
- The API token grants the permissions of the user who created it. Keep it in
  the ignored `.env` file.
- Dependabot does not update the pinned images. Review new releases manually.

## Acceptance scenarios

| ID | Scenario |
| --- | --- |
| DD1 | Compose rejects a configuration without the required secrets and accepts one that has them. |
| DD2 | A dependency scan writes XML, HTML and JSON reports. |
| DD3 | DefectDojo starts and answers only on the loopback address. |
| DD4 | Importing the same report twice creates no duplicates, and a finding marked as false positive between the imports keeps that state. |
| DD5 | A missing token, a missing or invalid report, a stopped server and a non-local address each produce a clear failure that does not print the token. |

## Verification

DD1 to DD5 passed on 2026-12-02 on Windows with Docker limited to 4 GB. For
DD4, the second import of the same report left all 20 findings unchanged and
kept the one marked as false positive.

## Excluded

Automatic upload from CI, Gitleaks and CodeQL results, npm dependencies and
container images. Automatic upload needs a reachable server and its own review.
