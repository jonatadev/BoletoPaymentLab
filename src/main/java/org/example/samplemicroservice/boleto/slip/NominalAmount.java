package org.example.samplemicroservice.boleto.slip;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Positive BRL amount representable in ten digits of cents (BANK_RULES B8). */
public record NominalAmount(BigDecimal value) {
    private static final BigDecimal MIN = new BigDecimal("0.01");
    private static final BigDecimal MAX = new BigDecimal("99999999.99");

    public NominalAmount {
        if (value == null
                || value.compareTo(MIN) < 0
                || value.compareTo(MAX) > 0
                || value.stripTrailingZeros().scale() > 2) {
            throw new SlipRuleViolation("amount", "must be between 0.01 and 99999999.99 in whole cents");
        }
        value = value.setScale(2, RoundingMode.UNNECESSARY);
    }

    /** Cents left-padded to the ten barcode positions 10–19. */
    public String cents() {
        return String.format("%010d", value.movePointRight(2).longValueExact());
    }
}
