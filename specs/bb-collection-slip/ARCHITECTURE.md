# Bank-format document architecture | implemented

The root Gradle Kotlin build uses Java 25, Spring Boot 4.2.0, PDFBox 3.0.8 and JUnit Platform. Retain the toolchain required by RES-BPL-001. The existing BoletoController and BoletoService handle issuance and lifecycle. PdfRenderer.render(Snapshot) currently has only the persisted educational fields. Adding bank fields to that record would change an existing public representation.

## Request path

1. A dedicated POST mapping in the boleto API binds a request DTO. Extend BoletoSecurity and BoletoOpenApi alongside the operation. Use the existing ProblemDetail conventions in BoletoErrorHandler.
2. A stateless application operation validates the request and selects a BankStrategy by bank code. Register strategies through Spring at the application boundary. Fail on duplicate registrations at startup and reject unknown codes. Keep the existing entity, snapshot and PDF GET contract intact.
3. Inside the framework-free domain, immutable party, agreement and collection terms use String identifiers, BigDecimal and LocalDate. BancoDoBrasilStrategy validates the agreement profile and produces the displayable nosso número, free field and bank details. Pure routines construct the barcode and derive its line. Do not expose separate public setters for date, value or identifiers after encoding.
4. Pass one immutable document model to the PDFBox adapter. It contains the original terms, the bank identification, the computed barcode and its line. Format the supplied amount in pt-BR. The adapter has no ability to choose an agreement profile or recompute the amount.
5. Encode ITF with a small local table and paint bar runs as PDF rectangles in physical units. Use ZXing core only as a test dependency, so the reader is independent of the encoder. Verify that decoding is configured for 44 digits. Use PDFBox for pages, text, vector paths and test rendering. Embed a subset of Liberation Sans Regular, which PDFBox bundles under the SIL Open Font License 1.1. Bold text is the same font with a stroked outline.
6. Return PDF bytes in memory. The operation needs no entity, migration, event, registration, token sent to a bank or durable PDF storage. Existing Envers and outbox semantics belong to issuance and lifecycle events.

A future bank supplies another strategy and fixtures, plus a bank-specific layout definition if needed. Domain packages import only Java; Spring, ZXing and PDFBox stay in adapters. Prefer small functions for one-off calculations over one service per digit rule.

## Failure and confidentiality

Validate all required fields, cash precision, identifier widths and date range before rendering. Allow document-presentation validation to report a field that cannot fit. Use fixed filenames and sanitized problem codes. Keep names, tax IDs, addresses, line, bars, payload and PDF bytes out of logs, exceptions exposed to clients, traces and fixtures containing real data. Rendering has no side effects to reverse if a font or output stream fails. Use per-document mutable PDF objects so concurrent requests cannot share content.
