package org.example.samplemicroservice.boleto.slip;

/**
 * The 44-digit barcode and its 47-digit digitable line (BANK_RULES B1, B4 and B5). Instances are built only from
 * encoded terms or a verified line, so both representations always agree.
 */
public record SlipCode(String barcode, String digitableLine) {
    private static final char BRL = '9';

    public SlipCode {
        SlipRuleViolation.digits(barcode, 44, "barcode");
        if (!line(barcode).equals(digitableLine)) {
            throw new SlipRuleViolation("digitableLine", "does not match the barcode");
        }
    }

    public static SlipCode encode(CollectionTitle title, BankStrategy strategy) {
        return encode(title, strategy.fields(title));
    }

    static SlipCode encode(CollectionTitle title, BankStrategy.BankFields fields) {
        var factor = DueDateFactor.of(title.dueDate());
        var withoutDigit =
                title.bankCode() + BRL + "%04d".formatted(factor) + title.amount().cents() + fields.freeField();
        var barcode = withoutDigit.substring(0, 4) + CheckDigits.barcode(withoutDigit) + withoutDigit.substring(4);
        return new SlipCode(barcode, line(barcode));
    }

    /** Rebuilds the barcode from a printed line, verifying the three field digits and the general digit. */
    public static SlipCode fromDigitableLine(String printed) {
        var raw = printed == null ? null : printed.replace(".", "").replace(" ", "");
        SlipRuleViolation.digits(raw, 47, "digitableLine");
        var field1 = checked(raw.substring(0, 10));
        var field2 = checked(raw.substring(10, 21));
        var field3 = checked(raw.substring(21, 32));
        var barcode =
                field1.substring(0, 4) + raw.charAt(32) + raw.substring(33) + field1.substring(4) + field2 + field3;
        var withoutDigit = barcode.substring(0, 4) + barcode.substring(5);
        if (CheckDigits.barcode(withoutDigit) != barcode.charAt(4) - '0') {
            throw new SlipRuleViolation("digitableLine", "has an invalid general check digit");
        }
        return new SlipCode(barcode, line(barcode));
    }

    private static String checked(String fieldWithDigit) {
        var body = fieldWithDigit.substring(0, fieldWithDigit.length() - 1);
        if (CheckDigits.modulo10(body) != fieldWithDigit.charAt(fieldWithDigit.length() - 1) - '0') {
            throw new SlipRuleViolation("digitableLine", "has an invalid field check digit");
        }
        return body;
    }

    private static String line(String barcode) {
        var field1 = barcode.substring(0, 4) + barcode.substring(19, 24);
        var field2 = barcode.substring(24, 34);
        var field3 = barcode.substring(34, 44);
        return dotted(field1 + CheckDigits.modulo10(field1))
                + " "
                + dotted(field2 + CheckDigits.modulo10(field2))
                + " "
                + dotted(field3 + CheckDigits.modulo10(field3))
                + " "
                + barcode.charAt(4)
                + " "
                + barcode.substring(5, 19);
    }

    private static String dotted(String field) {
        return field.substring(0, 5) + "." + field.substring(5);
    }
}
