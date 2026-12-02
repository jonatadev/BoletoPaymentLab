# Banco do Brasil collection slip PDF | review draft

Decision requested: approve a synthetic, stateless bank-format PDF operation in the existing modular monolith. This draft proposes a scoped revision to [RES-BPL-002](../requirements_catalog.md), which currently excludes even payment-like identifiers. The existing [issuance use case](../usecases/UC-BPL-001-emitir-boleto.md), S01/S06/S12, continues to use its persisted synthetic snapshot and educational PDF. Approval applies only to this new operation. Registration, Pix, settlement, CNAB processing, proposal slips and card bills are outside this revision.

## Use case and traceability

A lab user submits fictional collection data for bank 001 and receives a marked A4 specimen. A repeat request represents the same data without creating a title. The table cross-references the acceptance scenarios in [TEST_PLAN.md](TEST_PLAN.md).

| Draft requirement | Observable result | Scenario |
| --- | --- | --- |
| PDF-01 | Validate parties, dates, BRL amount and BB agreement profile before rendering. | T1, T4 |
| PDF-02 | Derive one 44-digit barcode and its matching 47-digit line. | T1–T4 |
| PDF-03 | Render the payer receipt and compensation slip at physical print size, with a readable ITF and visible test notice. | T5, T6 |
| PDF-04 | Return PDF or a structured failure from an authenticated POST. | T7 |
| PDF-05 | Keep domain rules independent of adapters and other banks. Preserve the original issuance lifecycle and confidentiality. | T7, T8 |

## Proposed HTTP contract

`POST /api/v1/boletos/pdf`, JSON input, PDF output (200, attachment, fixed synthetic filename, Cache-Control: no-store). Proposed JWT scope: `boletos:issue`. The client supplies no barcode, digitable line, calculated DV, registration status or PDF coordinates. Reject attempts to override derived values. No idempotency key is needed for a pure rendering operation. Use 400 INVALID_REQUEST for malformed or unsupported input, 401/403 for access failures and 500 PDF_RENDER_FAILED for rendering failure. Return application/problem+json for validation and render errors; field errors may identify paths and reasons without rejected values.

Proposed request body (illustrative fictional identifiers, no credentials):

```json
{
  "bankCode": "001", "agreement": "0500", "sequence": "9401448",
  "branch": "1606", "account": "06809350", "portfolio": "31",
  "beneficiary": {"name":"Beneficiário de Teste","taxId":"00000000000","address":"Rua de Teste, 1","city":"Cidade Modelo","state":"SP","postalCode":"00000000"},
  "payer": {"name":"Pagador de Teste","taxId":"00000000000","address":"Rua de Teste, 2","city":"Cidade Modelo","state":"SP","postalCode":"00000000"},
  "documentNumber":"LAB-001","documentType":"DM","documentDate":"2026-12-01",
  "processingDate":"2026-12-01","dueDate":"2026-12-15","amount":125.50,
  "instructions":"Documento de demonstração."
}
```

Request uses fixed-width digit strings for bank identifiers, ISO dates and decimal BRL. For this laboratory proposal, tax identifiers are synthetic display data validated for shape; the all-zero example is a placeholder. Accept an optional guarantor with name and tax ID. Require listed identification and document fields, reject blanks and unsupported profiles, validate dates as calendar dates and monetary limits per [BANK_RULES.md](BANK_RULES.md). Validate text against actual available space; return a field-specific error if mandatory content cannot fit. Never silently truncate.

## Review decisions

- APPROVED (repository owner, 2026-12-01), calculations only: the narrow exception to RES-BPL-002 for framework-free barcode, digitable line and check-digit rules (BANK_RULES B1–B9, scenarios T1–T4), the three documented regular profiles (4, 6 and qualifying 7 digits), nominal BRL values from 0.01 to 99,999,999.99, and rejection of the legacy unregistered profile, extended amounts and unsupported date cycles. This approval exposes no endpoint and renders no document.
- APPROVED (repository owner, 2026-12-02), rendering without an endpoint: the A4 specimen of [PDF_LAYOUT](PDF_LAYOUT.md), scenarios T5 and T6. Both copies always carry the fixed notice SEM VALOR PARA PAGAMENTO — AMBIENTE DE TESTES. The bank appears by name only, without its logo. Tax IDs are validated for shape only: 11 digits, or 12 alphanumeric characters plus 2 digits. The caller supplies the processing date.
- PENDENTE: the HTTP operation and the proposed authorization scope.
- Deliverables after approval include a synthetic HTTP example usable with a local token, a demonstration PDF and verification evidence. No bank authorization or registration is implied by producing the document.
