package org.example.samplemicroservice.boleto.slip;

/** Check-digit routines from the Banco do Brasil printing manual (BANK_RULES B4, B5 and B6). */
public final class CheckDigits {
    private CheckDigits() {}

    /** Modulo 10 for digitable-line fields: weights 2, 1 from the right, adding the digits of each product. */
    public static int modulo10(String digits) {
        var sum = 0;
        var weight = 2;
        for (var i = digits.length() - 1; i >= 0; i--) {
            var product = digit(digits, i) * weight;
            sum += product / 10 + product % 10;
            weight = weight == 2 ? 1 : 2;
        }
        return (10 - sum % 10) % 10;
    }

    /** General barcode check digit over the 43 digits without position 5. Results 0, 10 and 11 become 1. */
    public static int barcode(String digits43) {
        var d = 11 - weightedSum(digits43, 2, 9) % 11;
        return d == 0 || d == 10 || d == 11 ? 1 : d;
    }

    /** Nosso número check character: weights 9 down to 2 from the right, remainder 10 printed as X. */
    public static char ourNumber(String digits) {
        var remainder = weightedSumDescending(digits) % 11;
        return remainder == 10 ? 'X' : (char) ('0' + remainder);
    }

    private static int weightedSum(String digits, int first, int last) {
        var sum = 0;
        var weight = first;
        for (var i = digits.length() - 1; i >= 0; i--) {
            sum += digit(digits, i) * weight;
            weight = weight == last ? first : weight + 1;
        }
        return sum;
    }

    private static int weightedSumDescending(String digits) {
        var sum = 0;
        var weight = 9;
        for (var i = digits.length() - 1; i >= 0; i--) {
            sum += digit(digits, i) * weight;
            weight = weight == 2 ? 9 : weight - 1;
        }
        return sum;
    }

    private static int digit(String digits, int index) {
        var c = digits.charAt(index);
        if (c < '0' || c > '9') {
            throw new SlipRuleViolation("digits", "must be numeric");
        }
        return c - '0';
    }
}
