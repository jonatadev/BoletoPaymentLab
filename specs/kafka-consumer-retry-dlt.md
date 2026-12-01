# Kafka consumer retry and dead-letter recovery

**Status** — Retry and DLT routing are implemented. Manual replay of
verifiable records and its durable audit are specified in
[manual replay](kafka-dlt-manual-replay.md). Retention, invalid payload
reconstruction and partition-resume controls remain PENDENTE.

## Scope and traceability

This proposal covers the educational consumer of the boleto lifecycle
topic. It extends [RF-BPL-010 and RN-BPL-007](requirements_catalog.md)
and [UC-BPL-002](usecases/UC-BPL-002-boleto-lifecycle.md) S17–S19 and S21.
The [entity model](entity_model.md), [event contract](../docs-site/docs/referencia/eventos.md)
and [Outbox ADR](../docs-site/docs/decisoes/outbox.md) remain the baseline.

Today, the consumer records a PostgreSQL receipt keyed by `eventId`. Its
error handler caps the backoff interval at 30 seconds and classifies invalid
events as non-retryable. Its recoverer logs a warning. The relay already
persists its own retry schedule for publishing. This increment concerns
consumer recovery. Existing issuance, producer ordering, relay retries,
and domain data remain governed by their current contracts.

## Proposed retry and recovery policy

| Failure | Proposed handling |
| --- | --- |
| Recoverable database timeout, contention, or connection interruption | Allow one initial processing attempt and up to three retries. Target delays are 1, 2 and 4 seconds, plus bounded jitter of up to 20%. Preserve the partition processing order during retries. |
| Malformed JSON, invalid required fields, unsupported type or contract version | Skip processing retries and attempt dead-letter publication immediately. Use stable failure codes. |
| Unclassified application failure | Use the bounded processing retry budget, then attempt dead-letter publication. Preserve a safe diagnostic code for investigation. |
| DLT publication rejected, unavailable, or timed out | Keep the source offset uncommitted. Retry the transfer with its own budget of three attempts, including the first, with waits of 2 and 4 seconds between attempts. After exhaustion, pause the affected partition and alert an operator. Resume after an authorized operator resolves the failure and checks the blocked source position. |

Failed processing attempts roll back before retry or dead-letter
publication. Counts apply to one recovery cycle while the listener is
running. Redelivery after a restart can begin another cycle. Preserve the
source identity across cycles. A DLT send must have a broker acknowledgement
before the source offset can advance. A crash between these acknowledgements
can create duplicate DLT records. Use the original topic, partition and
offset to correlate these duplicates. Preserve the consumer receipt
identified by `eventId` as the business processing deduplication key.

## Ordering when an event goes to the DLT

**Recommendation for the current lab:** continue consuming from the
partition after the broker confirms the DLT write. Later events for the
same boleto may be processed while the earlier version awaits review.
The educational listener records independent receipts and does not derive
boleto state from preceding versions. A replay appends a new Kafka record,
so its receipt may arrive after receipts for later aggregate versions.

Treat the quarantined version as a gap in the consumer history until it
is resolved. Source publication order per boleto remains governed by the
Outbox. If a future consumer requires every preceding version to apply a
business effect, define durable per-boleto quarantine and buffering for
that consumer before enabling this continuation policy. Without buffering,
pausing the partition also delays other boletos assigned to it.

## DLT record and operational controls

- Derive the proposed topic from the configured source topic by appending
  `.dlt`. With the default source this is `boleto.lifecycle.v1.dlt`.
  Retain the source key and partition. Provision the required partitions
  and allow the application principal to publish to this specific topic.
- Preserve the original record value for restricted investigation and
  replay in the synthetic lab. Add the original topic, partition, offset,
  category, attempt count and failure time. Include `eventId` and
  `aggregateId` only when they can be parsed and validated. Forward only
  approved correlation headers. Keep raw values, request headers,
  credentials and stack traces out of logs and metrics.
- Propose seven days of DLT retention for the lab. Use a separate operator
  identity for inspection and replay. Alert on terminal failures, failed
  transfers, paused partitions and unresolved records nearing expiry.
  Use bounded metric labels such as failure category and outcome.

## Authorized replay

Replay is manual in the first increment. The operator selects the original
topic, partition and offset, verifies the cause has been resolved and
requests replay using a stable replay request ID. Record the source
identity, technical operator identity, instant and outcome in a durable
audit entry. Retrying the same request must remain auditable and safe.

Republish an unchanged valid record to the configured source topic with its
original Kafka key, `eventId` and `aggregateVersion`. A malformed or
unsupported record stays quarantined until its original identity and a
valid payload can be recovered from a trusted audit or Outbox record, or
the appropriate consumer is deployed. Record the reason for recovery. If
the identity cannot be verified, leave it in the DLT for investigation.
This process never runs the original HTTP command or changes the boleto.

Track broker-confirmed replay and consumer-confirmed processing separately.
If a receipt already exists or a crash causes a duplicate replay, the
consumer leaves the existing receipt intact. A failed replay remains
unresolved, including when it generates a second DLT entry. Retain the
original DLT record for audit and link subsequent attempts to it. Guard
against automatic replay loops and avoid resetting consumer group offsets.

## Candidate acceptance scenarios

These scenario IDs are local to this draft and supplement the current
UC-BPL-002 scenarios.

| ID | Proposed acceptance check |
| --- | --- |
| DLT-S01 | Inject two transient processing failures. The next attempt commits one receipt, the source offset advances and the DLT remains empty for the record. |
| DLT-S02 | Inject a persistent transient failure. Observe one initial attempt and three retries with delays in the proposed bounds. Verify acknowledged DLT publication precedes source offset advancement. |
| DLT-S03 | Send invalid JSON and a well-formed event with an unsupported version. Both go directly to the DLT with origin and safe failure codes. Only the parseable, validated identity is recorded. |
| DLT-S04 | Reject DLT writes. Verify that the source offset stays uncommitted and the partition pauses at the transfer limit. Restore access, authorize resume and verify recoverable redelivery. |
| DLT-S05 | Send versions for the same boleto around a terminal failure, plus a record for another boleto in the same partition. After DLT acknowledgement, later records proceed under the proposed policy and the failed version remains unresolved. |
| DLT-S06 | Replay after correction of the failure and verify one receipt for the original `eventId`. Submit the same replay request again and verify deduplication and retained audit evidence. |
| DLT-S07 | Simulate interruption after a DLT acknowledgement and before the source offset commit. Verify redelivery is safe and duplicate DLT records correlate to the same source identity. |
| DLT-S08 | Attempt replay without trusted identity and attempt replay with a principal lacking authorization. Verify both are rejected, the original record is retained and logs expose no raw data. |

Test classification and backoff with a controlled clock. For acknowledgement
ordering, partition pause and resume, and receipt deduplication, use local
Kafka and PostgreSQL integration tests. Check broker-committed offsets and
durable receipts directly, including across a consumer restart. Keep
UC-BPL-002 S17–S19 as regression coverage.

## Decisions for human review

- **PENDENTE** — Approve continuation after confirmed dead-letter routing
  for the current consumer and the conditions that require strict ordering.
- **PENDENTE** — Approve retry limits, timing, partition pause and the
  operational resume procedure. Confirm their behavior against the
  project's actual broker and listener configuration.
- **PENDENTE** — Approve topic naming, partition mapping, retention,
  payload handling and least-privilege ACLs.
- **PENDENTE** — Choose the operator interface, durable replay audit
  storage and authorization. Define who can investigate records with
  unverifiable identity and who can close an unresolved gap.

See [Spring Kafka error handling](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html)
for recovery mechanics.
