# Banco do Brasil rules and evidence

Primary source BB-PRINT: supplied Doc5175Bloqueto__Banco do Brasil.pdf, cover May 2019, 26 pages. Page numbers below are PDF pages. Cross-checked the factor against the [BB-hosted manual, Annex IV](https://www.bb.com.br/docs/pub/emp/empl/dwn/Doc5175Bloqueto.pdf#page=15).

| Rule | Implementation contract | BB-PRINT evidence |
| --- | --- | --- |
| B1 | Numeric ITF. One-based positions: 1–3 bank 001; 4 BRL 9; 5 general check digit; 6–9 due-date factor; 10–19 nominal cents; 20–44 bank-specific free field. Length 44. | §§2.3.1–2.3.2 pp. 4–5; Annexes VII–IX |
| B2 | Fixed-width identifiers are strings. Four-digit agreement + seven-digit sequence or six-digit agreement + five-digit sequence yields eleven digits. Display with a hyphen and the Annex XI check character. Free field = eleven raw digits + branch(4) + account(8) + portfolio(2). Branch, account and title DVs are excluded from the free field. | Annex VII p. 20, VIII p. 21, XI p. 25 |
| B3 | For seven-digit agreements above 1000000, concatenate agreement(7) and sequence(10). Display the 17 digits without an added DV. Free field = six zeros + those 17 digits + portfolio(2). Branch and account remain printable beneficiary data. Exactly 1000000 is outside the stated “above” condition. | Annex IX p. 22 |
| B4 | General DV: omit position 5. From the right multiply the remaining 43 digits by repeating weights 2 through 9. Let d = 11 − (sum mod 11). Map 0, 10 or 11 to 1; otherwise use d. The fifth digit is never zero. | Annex VI pp. 18–19 |
| B5 | Digitable line, 5 fields: positions 1–4 + 20–24; 25–34; 35–44; position 5 alone; positions 6–19. Append a modulo-10 DV to each of the first three. Multiply right-to-left by 2,1 alternately, add decimal digits of each product, DV = (10 − sum mod 10) mod 10. Print a dot after the first five digits of each checked field, single spaces between fields. Raw length 47. | §§2.3.4–5 pp. 5–6; Annex V pp. 16–17 |
| B6 | For the eleven-digit nosso número DV, multiply from the right by repeating weights 9 down to 2. Use sum mod 11, mapping 10 to X. Zero stays 0. This operation also applies to the printed branch/beneficiary codes where used as specified in Annex XI. Keep the display character separate from numeric bars. | Annex XI p. 25 |
| B7 | Historical cycle: from 2000-07-03 through 2025-02-21 use elapsed calendar days since 1997-10-07. From 2025-02-22 use 1000 + elapsed days since that date. Reject unsupported dates and results above 9999 pending an additional published cycle. Never infer a unique date from the factor alone. | Annex IV p. 15 |
| B8 | Positive BRL nominal amount, exactly representable in cents. Left-pad cents to ten digits. Use the same BigDecimal for amounts on both copies. Project limit 0.01–99,999,999.99 for this operation. Reject fractions of a cent. Annex IV describes an extended amount replacing the factor; this profile always includes a due date and factor. | §2.3.2 p. 4; Annex I pp. 7–9; Annex IV p. 15 |
| B9 | Agreement/sequence lengths are exact per profile. A supplied branch/account means the base number without DV; derive display DVs separately when required. Bank display 001-9 is independent of barcode position 5. | Annex I pp. 7–8; VII–IX pp. 20–22; XI p. 25 |

## Source discrepancies and boundaries

- The size cell for positions 20–44 on p. 4 says 03. The inclusive positions and profile tables on pp. 20–22 give 25. Use 25.
- Some footnotes on pp. 5–6 and the specific profiles point to different appendix numbers. Resolve by named algorithm and worked example: factor IV, line V, general DV VI, nosso número DV XI. Page 25 mentions 3 in prose but its worked sum of 221 gives remainder 1 and prints suffix 1. Page 17 repeats a field label and has inconsistent intermediate subtraction labels. Use the final printed line and the Annex V algorithm.
- Annex X pp. 23–24 defines a different six-digit agreement + 17 free digits + suffix 21 for legacy unregistered collection. No automatic fallback from a failed regular profile. Bank validation for real printing is described in §1.1.1 p. 2. Production issuance is outside this lab.
- BB-PAY, PgtVer03BB__Banco do Brasil.pdf, June 2026, 42 pages: file/lot headers pp. 5–11, payment records pp. 12–31 (J/J52 pp. 18–21), trailers/returns pp. 32–42. This specifies the payer's payment file. Its newer date does not supersede the beneficiary's printing rules. Its only Pix content is FGTS Digital (pp. 19–21: J52 carries a payload URL and TXID, launch form 47). Nothing in it applies to Bolecode issuance.
- ITAU, BOLECODE ITAU.pdf, 12 slides: a commercial deck with no BB free-field or print measurements. The bank supplies the detailed manual on request. Pix belongs to a separately specified milestone.
  - p. 8: the QR is dynamic, for immediate payment of the slip's original amount, and allows charges and discounts. Pix can be associated only at issuance, with any key type, and the slip itself is unchanged.
  - p. 11: reconciliation uses CNAB 400 (settlement write-off for QR payments, optionally hourly), CNAB 750 (24x7 QR payment returns), CNAB 240 statement categories 202 (slip) and 223 (Pix via QR), and a webhook on QR payment.
  - p. 2: an illustrative sample places the QR inside the instructions area of the compensation slip, with the Pix copy-and-paste text beneath. It gives no dimensions.
- The [BCB registration FAQ](https://www.bcb.gov.br/meubc/faqs/p/registro-do-boleto) describes presentation after registration. Every result of this unregistered lab operation carries the test marking in PDF_LAYOUT. No current portfolio entitlement can be inferred from these examples.

## Source handling

- BB-PRINT pages carry an "#interna" marking. Cite the [BB-hosted copy](https://www.bb.com.br/docs/pub/emp/empl/dwn/Doc5175Bloqueto.pdf) and page numbers only.
- ITAU forbids reproduction and redistribution without the bank's authorization. Restate page facts in our own words. Do not copy images or excerpts.
- Keep all three PDFs outside version control.
- The ITAU sample slip shows a payer name and tax ID. Never transcribe them into specs, fixtures or tests.

## Open decisions

- **PENDENTE** — Authoritative source for QR placement and size on a Bolecode, such as the bank's technical manual.
- **PENDENTE** — Model the simulated Pix as an immediate charge (`cob`, as ITAU p. 8 describes) or a due-date charge (`cobv`).
- **PENDENTE** — Public BCB sources to cite for the BR Code payload and Pix API fields.
