package org.example.samplemicroservice.boleto.slip;

/**
 * Signals input that the collection slip rules cannot encode. The message names the field and never the rejected
 * value, so callers can expose it without leaking identifiers.
 */
public final class SlipRuleViolation extends IllegalArgumentException {
    private final String field;
    private final String reason;

    public SlipRuleViolation(String field, String reason) {
        super(field + ": " + reason);
        this.field = field;
        this.reason = reason;
    }

    public String field() {
        return field;
    }

    public String reason() {
        return reason;
    }

    /** The same violation reported by the path of its enclosing object, such as {@code payer.taxId}. */
    public SlipRuleViolation within(String parent) {
        return new SlipRuleViolation(parent + "." + field, reason);
    }

    static String text(String value, String field) {
        if (value == null || value.isBlank() || value.chars().anyMatch(Character::isISOControl)) {
            throw new SlipRuleViolation(field, "must be a single line of non-blank text");
        }
        return value.strip();
    }

    static String digits(String value, int length, String field) {
        if (value == null || value.length() != length || !value.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw new SlipRuleViolation(field, "must have exactly " + length + " digits");
        }
        return value;
    }
}
