# Manual replay of Kafka dead-letter records

**Status** — Approved for implementation. Retention automation, recovery
of invalid payloads and partition resume remain PENDENTE.

## Scope and current behavior

This proposal completes the manual recovery workflow in
[Kafka consumer retry and DLT](kafka-consumer-retry-dlt.md), particularly
DLT-S06 and DLT-S08, while preserving the acknowledgement ordering in
DLT-S02 and DLT-S07. See [RF-BPL-010 and RN-BPL-007](requirements_catalog.md),
[UC-BPL-002](usecases/UC-BPL-002-boleto-lifecycle.md) S18–S19, and the
[event model](entity_model.md).

The reviewed GitHub main at `6f50835` publishes dead letters to the source
partition number and carries the original topic, partition and offset in
headers. After DLT acknowledgement, later records may proceed, including
later versions of the same boleto. The educational consumer records
receipts independently by `eventId`. Replay may therefore create a receipt
after receipts for later versions.

The first replay increment covers already valid records whose processing
failure has been resolved. Retention policy, recovery of malformed payloads
from authoritative records, automated replay, and an operator interface for
resuming a paused consumer partition are separate design decisions.

## Proposed operator workflow

1. An authenticated operator selects a record by DLT partition and offset.
   The service resolves exactly that record from the configured DLT and
   validates its source headers, supported event contract and original
   Kafka key. The operator supplies a stable replay request UUID.
2. Persist a replay audit record with the operator subject, DLT coordinates,
   source topic, partition and offset, event ID, request UUID and timestamps.
   Store outcomes without persisting the raw message in the audit table.
3. Republish the original value to the configured lifecycle topic using the
   original Kafka key and preserving `eventId` and `aggregateVersion`.
   Record broker acknowledgement independently of consumer processing.
4. Use the durable consumer receipt to report whether the event ID has been
   processed. An existing receipt proves processing of that identity and
   does not identify which delivery created it.

Missing or expired DLT records, mismatched origins and unsupported or
unverifiable event identities are rejected. Retain the original DLT record
subject to the topic retention policy. Recovery from an authoritative Outbox
or audit record needs an explicit matching rule and separate approval.
Replay does not invoke the boleto HTTP command or reset consumer offsets.

## Proposed access and consistency rules

- Expose PUT and GET on `/api/v1/ops/kafka/replays/{requestId}` when Kafka
  events are enabled. Require `ops:kafka-replay` and the normal API audience.
  A dedicated Keycloak client receives the scope. The backend principal
  reads only the configured DLT in addition to its existing permissions.
  The operator uses the API and receives no broker credential.
- PUT accepts a DLT `partition` and `offset`, both nonnegative. Return 200
  after broker acknowledgement, 400 for malformed requests, 404 for missing
  records or requests, 409 for request identity conflicts and 422 for an
  unverifiable record. Return 503 for unavailable storage or broker
  acknowledgement. GET reports durable audit state and receipt presence.
- Verify the key and the event ID, aggregate ID, aggregate version, event
  type and correlation ID against the existing business audit. Keep DLT
  payloads and raw headers out of responses, logs and metrics.
- Store the replay request before sending to Kafka. The same request UUID
  with different DLT coordinates conflicts. The same request and coordinates
  return the recorded outcome after broker confirmation. Serialize concurrent
  submissions for the same request. A confirmed request is not republished
  on a routine retry.
- If Kafka acknowledgement is ambiguous, the request remains unresolved.
  An authorized retry may republish after a crash between broker acknowledgement
  and recording it. Preserve the same event identity and rely on the
  existing receipt uniqueness to make a duplicate delivery safe.
- Correlate duplicate DLT records by the original source tuple. Keep
  replay request identity distinct from event identity and link a second
  DLT entry to the replay request. Expose separate counts for accepted,
  broker-confirmed, failed and rejected replay attempts.

## Candidate acceptance scenarios

| ID | Behavior to verify |
| --- | --- |
| REPLAY-S01 | Replay a valid dead letter after the failure clears. Kafka acknowledges the original key and event, the consumer creates one receipt and the audit records broker and processing outcomes separately. |
| REPLAY-S02 | Submit the same request twice, including concurrently. Verify a single normal publication. Reusing the UUID with different source coordinates conflicts. |
| REPLAY-S03 | Interrupt execution after Kafka acknowledges and before the audit outcome is committed. Retry the request and verify exactly one durable consumer receipt. |
| REPLAY-S04 | Reject anonymous or under-scoped access, a DLT record with unsupported identity, and an expired or missing offset. Verify no publication and no raw message in responses or logs. |
| REPLAY-S05 | Replay an earlier version after a later version is processed. Verify that receipt deduplication remains intact and the boleto and its business audit are unchanged. |

Derive integration tests from the existing Kafka and PostgreSQL fixtures.
Test the authorization boundary separately. Verify broker offsets, replay
audit state and consumer receipts without using production data.

## Decisions for review

- **PENDENTE** — Define retention automation for replay audit and DLT data.
- **PENDENTE** — Define trusted reconstruction of invalid payloads and the
  operator procedure for resuming a partition paused by the DLT recoverer.
