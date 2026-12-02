package org.example.samplemicroservice.boleto.slip;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Scenario T2: vectors from BB-PRINT Annexes V, VI and XI plus isolated boundary inputs. */
class CheckDigitsTests {

    @ParameterizedTest
    @CsvSource({"001905009,5", "4014481606,9", "0680935031,4", "0,0"})
    void t2ShouldComputeModulo10FieldDigits(String field, int expected) {
        assertThat(CheckDigits.modulo10(field)).isEqualTo(expected);
    }

    @Test
    void t2ShouldComputeTheAnnexVIGeneralDigit() {
        // Annex VI: weighted sum 712, 712 mod 11 = 8, general digit 11 - 8 = 3.
        assertThat(CheckDigits.barcode("0019373700000001000500940144816060680935031")).isEqualTo(3);
    }

    @Test
    void t2ShouldMapGeneralExceptionValuesToOne() {
        assertThat(CheckDigits.barcode("0".repeat(43))).isEqualTo(1);
        // A final 6 weighs 12, remainder 1, so 11 - 1 = 10 also maps to 1.
        assertThat(CheckDigits.barcode("0".repeat(42) + "6")).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"05009401448,1", "0,0", "6,X"})
    void t2ShouldComputeOurNumberDigits(String ourNumber, char expected) {
        assertThat(CheckDigits.ourNumber(ourNumber)).isEqualTo(expected);
    }
}
