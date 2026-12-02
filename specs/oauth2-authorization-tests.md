# OAuth2 authorization tests

Status: Approved for implementation on 2026-12-02.

## Traceability

- [UC-BPL-002](usecases/UC-BPL-002-boleto-lifecycle.md), S20: missing or invalid
  JWT returns 401, insufficient scope returns 403, and an authorized request
  succeeds.
- RNF-BPL-003: protect the delivery path without weakening application security.
- RES-BPL-004: record scope and acceptance criteria before implementation.
- [Issue 24](https://github.com/jonatadev/BoletoPaymentLab/issues/24).

## Problem

The API defines a scope for each route, but tests covered insufficient scope on
four routes and invalid tokens on one. The tokens came from a test issuer, so a
difference between the versioned Keycloak realm and the API rules could go
unnoticed.

## Scope

Add tests for the existing rules. Application behavior does not change. A defect
found by these tests requires its own review before it is fixed.

## Decisions

1. A route table covers every protected API, replay and metrics operation. It
   runs against the in-memory database because authorization precedes the
   handlers.
2. Checks that a rejected command changes nothing run on PostgreSQL, which
   issuance requires.
3. Realm tests start the Keycloak version used by the local stack and import
   `infra/keycloak/boleto-lab-realm.json`. Keycloak generates the client secrets
   during the import. Tests read them through the admin API, with a random
   administrator password, and do not log them.

## Acceptance scenarios

| ID | Scenario |
| --- | --- |
| SEC-S01 | Every protected route returns 401 without a token and 403 with every scope except the required one. The required scope alone is enough. |
| SEC-S02 | An invalid issuer, audience, expiration, not-before time, signature or algorithm returns 401. |
| SEC-S03 | An undeclared route returns 403 even with every scope. |
| SEC-S04 | A rejected issuance, payment or cancellation leaves boletos and events unchanged. |
| SEC-S05 | Tokens issued by Keycloak to each realm client carry only the documented scopes and the `boleto-api` audience, and the API enforces them. |

## Excluded

Tenant and resource ownership, rate limiting, the MCP server, whose contract
tests already cover token validation, and the Authorization Code flow.
