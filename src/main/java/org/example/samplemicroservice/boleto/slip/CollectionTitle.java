package org.example.samplemicroservice.boleto.slip;

import java.time.LocalDate;

/**
 * Fixed-width bank identifiers and terms of one synthetic title. Identifiers stay strings so leading zeros survive.
 * Branch and account are the base numbers without their check digits (BANK_RULES B9).
 */
public record CollectionTitle(
        String bankCode,
        String agreement,
        String sequence,
        String branch,
        String account,
        String portfolio,
        LocalDate dueDate,
        NominalAmount amount) {

    public CollectionTitle {
        SlipRuleViolation.digits(bankCode, 3, "bankCode");
        SlipRuleViolation.digits(branch, 4, "branch");
        SlipRuleViolation.digits(account, 8, "account");
        SlipRuleViolation.digits(portfolio, 2, "portfolio");
        if (agreement == null || sequence == null) {
            throw new SlipRuleViolation("agreement", "and sequence are required");
        }
        if (dueDate == null) {
            throw new SlipRuleViolation("dueDate", "is required");
        }
        if (amount == null) {
            throw new SlipRuleViolation("amount", "is required");
        }
    }
}
