package org.example.samplemicroservice.boleto.slip;

/**
 * Regular registered profiles of Banco do Brasil (BANK_RULES B2, B3 and B6). The legacy unregistered profile of
 * Annex X is rejected rather than used as a fallback.
 */
public final class BancoDoBrasilStrategy implements BankStrategy {
    private static final long SEVEN_DIGIT_THRESHOLD = 1_000_000L;

    @Override
    public String bankCode() {
        return "001";
    }

    @Override
    public BankFields fields(CollectionTitle title) {
        if (!bankCode().equals(title.bankCode())) {
            throw new SlipRuleViolation("bankCode", "is not handled by this strategy");
        }
        var agreement = title.agreement();
        var sequence = title.sequence();
        return switch (agreement.length()) {
            case 4 -> elevenDigit(title, agreement, SlipRuleViolation.digits(sequence, 7, "sequence"));
            case 6 -> elevenDigit(title, agreement, SlipRuleViolation.digits(sequence, 5, "sequence"));
            case 7 -> seventeenDigit(title, agreement, SlipRuleViolation.digits(sequence, 10, "sequence"));
            default -> throw new SlipRuleViolation("agreement", "must have 4, 6 or 7 digits");
        };
    }

    private static BankFields elevenDigit(CollectionTitle title, String agreement, String sequence) {
        var ourNumber = SlipRuleViolation.digits(agreement, agreement.length(), "agreement") + sequence;
        var freeField = ourNumber + title.branch() + title.account() + title.portfolio();
        return printed(title, freeField, withDigit(ourNumber));
    }

    private static BankFields seventeenDigit(CollectionTitle title, String agreement, String sequence) {
        SlipRuleViolation.digits(agreement, 7, "agreement");
        if (Long.parseLong(agreement) <= SEVEN_DIGIT_THRESHOLD) {
            throw new SlipRuleViolation("agreement", "with 7 digits must be above 1000000");
        }
        var ourNumber = agreement + sequence;
        return printed(title, "000000" + ourNumber + title.portfolio(), ourNumber);
    }

    private static BankFields printed(CollectionTitle title, String freeField, String ourNumberDisplay) {
        return new BankFields(
                freeField,
                ourNumberDisplay,
                "Banco do Brasil SA",
                "001-9",
                withDigit(title.branch()) + " / " + withDigit(title.account()));
    }

    /** Annex XI applies the same check character to nosso número, branch and beneficiary code. */
    private static String withDigit(String number) {
        return number + "-" + CheckDigits.ourNumber(number);
    }
}
