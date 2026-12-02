package org.example.samplemicroservice.boleto.document;

import java.util.Arrays;

/** Interleaved 2 of 5 with a 3:1 wide-to-narrow ratio. Widths alternate bar, space, starting with a bar. */
final class ItfBars {
    private static final String[] DIGITS = {
        "11331", "31113", "13113", "33111", "11313", "31311", "13311", "11133", "31131", "13131"
    };

    private ItfBars() {}

    static int[] modules(String digits) {
        if (!digits.matches("([0-9]{2})+")) {
            throw new IllegalArgumentException("ITF needs an even number of digits");
        }
        var widths = new StringBuilder("1111");
        for (var pair = 0; pair < digits.length(); pair += 2) {
            var bars = DIGITS[digits.charAt(pair) - '0'];
            var spaces = DIGITS[digits.charAt(pair + 1) - '0'];
            for (var element = 0; element < 5; element++) {
                widths.append(bars.charAt(element)).append(spaces.charAt(element));
            }
        }
        return widths.append("311").chars().map(width -> width - '0').toArray();
    }

    static int total(int[] modules) {
        return Arrays.stream(modules).sum();
    }
}
