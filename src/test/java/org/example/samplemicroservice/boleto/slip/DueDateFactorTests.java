package org.example.samplemicroservice.boleto.slip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Scenario T3: boundaries of the two factor cycles from BB-PRINT Annex IV, p. 15. */
class DueDateFactorTests {

    @ParameterizedTest
    @CsvSource({
        "2000-07-03,1000",
        "2000-07-04,1001",
        "2010-11-17,4789",
        "2025-02-21,9999",
        "2025-02-22,1000",
        "2025-02-23,1001"
    })
    void t3ShouldComputeFactorsAcrossTheCycleBoundary(LocalDate dueDate, int expected) {
        assertThat(DueDateFactor.of(dueDate)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2000-07-02", "2049-10-14"})
    void t3ShouldRejectDatesOutsideTheSupportedCycles(LocalDate dueDate) {
        assertThatThrownBy(() -> DueDateFactor.of(dueDate)).isInstanceOf(SlipRuleViolation.class);
    }
}
