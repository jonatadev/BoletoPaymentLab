# Delivery sequence | all stages approved

| Stage | Work and evidence | Status |
| --- | --- | --- |
| 1. Baseline | Inspect repository specs, Gradle dependencies, controller, error/security handling, snapshot and PDF adapter; compare all three supplied manuals and verify Annex IV against BB. | Reviewed for draft |
| 2. Review | Review [scope and proposed HTTP contract](SPEC.md), [bank rules](BANK_RULES.md), [architecture](ARCHITECTURE.md), [physical layout](PDF_LAYOUT.md) and [acceptance scenarios](TEST_PLAN.md). Resolve SPEC decisions, record approval and incorporate the scoped RES-BPL-002 revision in the catalog. | Calculations approved 2026-12-01, rendering, tax-ID shape and HTTP operation approved 2026-12-02 ([SPEC](SPEC.md#review-decisions)) |
| 3. Domain | Implement synthetic parties/terms, validation and strategy selection. Run T4 and T8 domain cases. | Implemented |
| 4. Algorithms | Implement B1–B9, independent vectors, fixed-width and date boundaries. Run T1–T4. | Implemented |
| 5. Rendering | Implement geometry, font embedding, fit checks, ITF bars and test marking. Run T5 and prepare T6 print evidence. | Implemented; printed-sheet evidence for T6 PENDENTE |
| 6. API | Implement the JSON-to-PDF POST, explicit route authorization, structured failures, OpenAPI and Postman/HTTP example. Update the Portuguese portal for confirmed behavior. Run T7–T8. | Implemented |
| 7. Release evidence | Run Gradle checks/build and portal verification. Deliver fictional PDF, executable HTTP example, dimensions and decode evidence. Record printed-sheet results and gaps. | Automated evidence recorded; printed-sheet evidence for T6 PENDENTE |

At each milestone report paths, decisions, scenario IDs, commands, results and open items. Registration, settlement, production credentials and Pix require separate requirements and provider evidence.
