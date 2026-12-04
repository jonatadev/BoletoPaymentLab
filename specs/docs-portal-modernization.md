# Documentation portal modernization

Status: Approved for implementation on 2026-12-03.

## Scope and traceability

Improve how the Docusaurus portal and the README present the existing system.
The documented behavior is defined by RF-BPL-001 through RF-BPL-010 and
RNF-BPL-003/004 in [the requirements catalog](requirements_catalog.md),
[UC-BPL-001](usecases/UC-BPL-001-emitir-boleto.md) and
[UC-BPL-002](usecases/UC-BPL-002-boleto-lifecycle.md). The REST reference
extends OAS-S05 of [the OpenAPI specification](openapi-documentation.md).

Keep the REST API, Kafka events, migrations, security rules and runtime
configuration unchanged. Keep Docusaurus, the current page URLs and Brazilian
Portuguese as the portal language. Generated contract references stay in
English, like their source contracts.

## Deliveries

Each delivery is a separate pull request, in this order.

### 1. Portal finish

- Add a GitHub link, an edit link and the last update date to the pages. CI
  checks out the full Git history, because the dates come from it.
- Give every page a description and the portal a social sharing image.
- Highlight the languages used in code blocks, including HTTP.
- Keep wide tables readable on narrow viewports.
- Fail the build on broken internal anchors.

### 2. REST reference

- Generate one page per operation from
  `docs-site/static/openapi/boleto-payment-lab-v1.yaml`, inside the portal
  navigation, theme and local search. Generated pages stay out of Git.
- Disable sending requests from the portal. The contract declares the current
  origin as its server, which is GitHub Pages on the published site. Code
  samples use placeholder tokens.
- Turn the current API page into a usage guide. Keep the dead-letter replay
  routes there, because the OpenAPI contract excludes administrative routes.

### 3. Content organization

- Split the observability page into an explanation, a request tracing tutorial,
  a Grafana Cloud guide and a metrics reference. Keep the current URL for the
  explanation.
- Reduce the README to an overview, a quick start, verification commands,
  secret scanning and links. Before removing a passage, confirm that the portal
  covers it or move it there.

### 4. Event contract and assistant-friendly output

- Publish an AsyncAPI 3.0 contract for `boleto.lifecycle.v1` and
  `boleto.lifecycle.v1.dlt`. It describes the current messages, keys and
  headers. The dead-letter value is an unvalidated string that can be absent.
- Compare the contract with the event record, the event types and the consumer
  validation in an automated test, and validate its syntax before the build.
- Generate `llms.txt`, `llms-full.txt` and a Markdown version of the pages
  during the build, from public portal content only.

## Acceptance scenarios

| ID | Acceptance scenario |
| --- | --- |
| DOC-S01 | Every authored page has a description, an edit link and an update date taken from the Git history. |
| DOC-S02 | Every operation in the published OpenAPI contract has a reference page, and no portal page sends API requests. |
| DOC-S03 | The local search finds content from the generated REST reference. |
| DOC-S04 | The build fails on a broken internal link or anchor and passes on the delivered content. |
| DOC-S05 | Every page URL that existed before this work still resolves. |
| DOC-S06 | An automated test fails when the AsyncAPI contract and the v1 event code differ in fields, required fields or event types. |
| DOC-S07 | `llms.txt` lists the portal pages and its links resolve on the built site. |
| DOC-S08 | Changed pages work with keyboard navigation, at a 375 px viewport and in both color themes. |

## Verification

Run the portal typecheck and build for each delivery, and check DOC-S08 in a
browser against the static build. Delivery 4 also runs the Java formatting
check and unit tests. Scan staged changes and the commit range with Gitleaks.
Compare the initial JavaScript size of the home page before and after the
deliveries that add a contract renderer.

## Out of scope

- Event schema versioning and compatibility tests between versions, which stay
  in the portal roadmap.
- An English translation of the portal and versioned documentation.
- Changes to the package structure of the Java services.

## Decisions for review

- Use `docusaurus-plugin-openapi-docs` for the REST reference. If it fails the
  build or keyboard navigation, use `redocusaurus` with the same contract. In
  that case DOC-S03 cannot be met and needs a new review.
- Use `@asyncapi/react-component` to render the event contract, loaded only on
  its own page.
- Use `docusaurus-plugin-llms` for the assistant-friendly output.

This work introduces no business decision. No item is PENDENTE.
