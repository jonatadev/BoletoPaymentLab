package org.example.samplemicroservice.boleto.slip;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Due-date factor with the 2025 restart (BANK_RULES B7). A factor alone never identifies a unique date. */
public final class DueDateFactor {
    static final LocalDate FIRST_CYCLE_BASE = LocalDate.of(1997, 10, 7);
    static final LocalDate FIRST_CYCLE_START = LocalDate.of(2000, 7, 3);
    static final LocalDate SECOND_CYCLE_START = LocalDate.of(2025, 2, 22);
    private static final int MIN = 1000;
    private static final int MAX = 9999;

    private DueDateFactor() {}

    public static int of(LocalDate dueDate) {
        if (dueDate == null || dueDate.isBefore(FIRST_CYCLE_START)) {
            throw new SlipRuleViolation("dueDate", "is before the supported factor cycles");
        }
        var factor =
                dueDate.isBefore(SECOND_CYCLE_START)
                        ? ChronoUnit.DAYS.between(FIRST_CYCLE_BASE, dueDate)
                        : MIN + ChronoUnit.DAYS.between(SECOND_CYCLE_START, dueDate);
        if (factor > MAX) {
            throw new SlipRuleViolation("dueDate", "is beyond the published factor cycle");
        }
        return (int) factor;
    }
}
