# Authorized resume after DLT transfer failure

**Status:** PENDENTE — review before implementation.

This proposal refines `DLT-S04` in the [retry and DLT specification](kafka-consumer-retry-dlt.md).
It links `RF-BPL-010` to [UC-BPL-002](usecases/UC-BPL-002-boleto-lifecycle.md)
and the Outbox and consumer receipt concepts in the [entity model](entity_model.md).
The transactional invariant `RN-BPL-007` remains in force.

## Current behavior and scope

`BoletoEventDltRecoverer` requests a pause after exhausting DLT publication
attempts and propagates the failure. The existing [manual replay](kafka-dlt-manual-replay.md)
handles records already in the DLT. This proposal covers the source record
still awaiting transfer. Retention and repair of malformed payloads are
separate roadmap items.

## Proposed operator flow

1. An authorized operator identifies the blocked consumer group, topic,
   partition and source offset, then resolves the cause of the transfer failure.
2. The operator requests resume for those coordinates. Record the actor,
   timestamp, request ID and outcome without storing the message body.
   Reject unauthorized requests and stale coordinates. Repeated requests must
   have one effective resume for the same pause.
3. The active owner of the partition resumes consumption from the blocked
   position. The original record is eligible for the existing processing and
   DLT policy. A resume request alone must never advance the source offset.
4. If processing succeeds, the normal receipt and offset rules apply. If DLT
   transfer is required, confirm Kafka acknowledgement before advancing. If
   transfer fails again, pause again at the blocked position and expose that
   outcome to the operator. Report resume acceptance separately from recovery.

**PENDENTE:** Choose the operation interface and dedicated permission.
Decide whether pauses must survive restarts and rebalances. The implementation
must define how the current partition owner is found and how ownership changes
invalidate stale requests. Confirm the audit retention period separately.

## Acceptance scenarios

| ID | Verification |
| --- | --- |
| RESUME-S01 | With Kafka, fail DLT publication, restore writes and authorize resume. Verify processing restarts at the blocked record and the source offset advances only after recovery. |
| RESUME-S02 | Submit unauthorized, stale and concurrent duplicate requests. Verify authorization and auditing and assert a single effective resume for a valid pause. |
| RESUME-S03 | Keep DLT unavailable after resume. Verify the source offset does not advance and the partition pauses again. |
| RESUME-S04 | Transfer partition ownership while a resume request is pending. Verify a stale owner cannot resume consumption and assert the approved restart and rebalance behavior. |

Use unit tests for authorization, request matching and audit decisions, and
Kafka integration tests for partition ownership, redelivery and committed
offsets. Preserve the existing `DLT-S04` and `DLT-S07` guarantees.
