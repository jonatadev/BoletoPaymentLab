package org.example.samplemicroservice.boleto.slip;

/**
 * Signals input that the collection slip rules cannot encode. The message names the field and never the rejected
 * value, so callers can expose it without leaking identifiers.
 */
public final class SlipRuleViolation extends IllegalArgumentException {
    private final String field;

    SlipRuleViolation(String field, String reason) {
        super(field + ": " + reason);
        this.field = field;
    }

    public String field() {
        return field;
    }

    static String digits(String value, int length, String field) {
        if (value == null || value.length() != length || !value.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw new SlipRuleViolation(field, "must have exactly " + length + " digits");
        }
        return value;
    }
}
