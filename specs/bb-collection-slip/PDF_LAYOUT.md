# One-page A4 specimen | print layout

BB-PRINT denotes the May 2019 manual identified in [BANK_RULES.md](BANK_RULES.md). All dimensions below refer to the sheet at actual size. Keep a single geometry definition in millimetres. Convert once at the adapter boundary with pt = mm × 72 / 25.4. PDFBox's origin is bottom left. Define boxes relative to sheet or slip explicitly.

| Element | Acceptance rule | Evidence |
| --- | --- | --- |
| Sheet and copies | A4 portrait. Receipt above; compensation slip at bottom. Slip height 95–108 mm, width 170–216 mm, within sheet. Dotted separation recommended. Prefer black on white; ideal paper 75 g/m², minimum 50. | §2.1.1–3 p. 2 |
| Header | Bank name on left, optional logo, bold 001-9 immediately to its right. Bank-code glyph height 5 mm and specified stroke 1.2 mm. Line starts next, aligned at upper right, glyph height 3.5–4.5 mm, stroke 0.3 mm. Measure actual glyphs; point size alone does not establish ink height. | §§2.2.1, 2.3.5 pp. 2, 6; Annex I p. 7 |
| Footer | ITF at lower left below grid, printed width 103 mm and height 13 mm. Leave at least 5 mm between form's left edge and first bar; bar centre at least 12 mm above slip bottom. Preserve clear white space at both ends; the manual specifies the left minimum. Reserve right side for mechanical authentication, label up to 2 mm with 0.3 mm strokes. | §§2.2.1, 2.3.3 pp. 2–3, 5 |
| Receipt | Bank header; payer name, tax ID and address; guarantor if present; nosso número, document number, due date, amount; beneficiary name, tax ID and address; branch/account; authentication area. Printed line recommended. Additional barcode on receipt is recommended by BB, optional for the lab. | §2.2.3 pp. 3–4; Annex III pp. 13–14 |
| Compensation grid | Match Annex I A–J. Print “Pagável em qualquer banco”, due date, beneficiary/tax ID, branch/account, document date/number/type, acceptance N, processing date, nosso número. Bank-use box blank; portfolio, currency R$, nominal amount; index quantity/unit value only when applicable. Instructions and adjustment boxes, charged amount, payer name/tax ID/address/city/state/CEP and guarantor if applicable. Leave settlement-entry and authentication cells available. | Annex I pp. 7–9; final sample p. 17 |

## Engineering choices proposed for the specimen

Use a 190 × 100 mm slip centred on the 210 × 297 mm page, 10 mm from the sheet bottom. Start bars 6 mm from the slip left edge and centre them 13 mm above its bottom. Measure the first through last inked bar separately from the quiet zones. Match receipt row order to Annex III and slip to Annex I. Calibrate cell widths against the two sample forms. These offsets, body font, point sizes outside the named glyphs and individual cell widths are design choices: BB permits variable cell lengths and supplies no universal body typeface or precise page margins.

Embed a licensed font with Portuguese and em-dash glyphs. Draw lines, text and ITF bars programmatically. Measure text widths and wrap legal names and addresses into reserved rows. Reject unrepresentable input if the whole text cannot fit. Use monochrome text on each detachable copy: **SEM VALOR PARA PAGAMENTO — AMBIENTE DE TESTES**. Position outside the bank line, barcode, white zones and mandatory grid text. Validate at actual print size as described in [TEST_PLAN.md](TEST_PLAN.md).

On the slip, the notice occupies the lower part of the beneficiary information box, which BB leaves for free use. That leaves three lines for instructions.

## Measured result and known deviation

Measured on the rasterized demonstration PDF, not on paper. T5 asserts every row except the two strokes, which were measured once at 1200 DPI.

| Element | Rule | Result |
| --- | --- | --- |
| Barcode | 103 × 13 mm, 5 mm left minimum, centre 12 mm minimum | Within 0.2 mm, 6 mm left, centre at 13 mm |
| Bank code height | 5 mm | Within 0.15 mm |
| Bank code stroke | 1.2 mm | About 1.2 mm |
| Digitable line height | 3.5–4.5 mm | Within range, near the minimum |
| Digitable line stroke | 0.3 mm | **Deviation:** about 0.44 mm, the natural stem of the embedded font |

The line takes about 143 of the 190 mm, so it cannot grow without a wider slip. Meeting the 0.3 mm stroke needs a lighter licensed font. PENDENTE: accept the deviation for the specimen or choose that font.
