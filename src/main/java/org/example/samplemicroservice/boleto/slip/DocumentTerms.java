package org.example.samplemicroservice.boleto.slip;

import java.time.LocalDate;

/** Descriptive terms of the originating document. Instructions may span lines and may be empty. */
public record DocumentTerms(
        String number, String type, LocalDate documentDate, LocalDate processingDate, String instructions) {
    public DocumentTerms {
        number = SlipRuleViolation.text(number, "documentNumber");
        type = SlipRuleViolation.text(type, "documentType");
        if (documentDate == null) {
            throw new SlipRuleViolation("documentDate", "is required");
        }
        if (processingDate == null) {
            throw new SlipRuleViolation("processingDate", "is required");
        }
        instructions = instructions == null ? "" : instructions.strip();
    }
}
