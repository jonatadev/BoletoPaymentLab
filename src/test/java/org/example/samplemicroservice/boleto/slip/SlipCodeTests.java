package org.example.samplemicroservice.boleto.slip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Scenario T1: the worked example of BB-PRINT Annex V, pp. 16–17. Expected values are the printed literals. */
class SlipCodeTests {
    private static final String MANUAL_BARCODE = "00193373700000001000500940144816060680935031";
    private static final String MANUAL_LINE = "00190.50095 40144.816069 06809.350314 3 37370000000100";

    private final BankStrategy bb = new BancoDoBrasilStrategy();

    @Test
    void t1ShouldEncodeTheManualExample() {
        var title =
                new CollectionTitle(
                        "001",
                        "0500",
                        "9401448",
                        "1606",
                        "06809350",
                        "31",
                        LocalDate.of(2007, 12, 31),
                        new NominalAmount(new BigDecimal("1.00")));

        var code = SlipCode.encode(title, bb);

        assertThat(code.barcode()).isEqualTo(MANUAL_BARCODE);
        assertThat(code.digitableLine()).isEqualTo(MANUAL_LINE);
    }

    @Test
    void t1ShouldRebuildTheBarcodeFromThePrintedLine() {
        var code = SlipCode.fromDigitableLine(MANUAL_LINE);

        assertThat(code.barcode()).isEqualTo(MANUAL_BARCODE).startsWith("001");
        assertThat(code.digitableLine()).isEqualTo(MANUAL_LINE);
    }

    @Test
    void t1ShouldAcceptTheBarcodeLiteralFromAnnexV() {
        assertThat(new SlipCode(MANUAL_BARCODE, MANUAL_LINE).digitableLine()).startsWith("00190.50095");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "00190.50096 40144.816069 06809.350314 3 37370000000100", // field 1 check digit
                "00190.50095 40144.816068 06809.350314 3 37370000000100", // field 2 check digit
                "00190.50095 40144.816069 06809.350315 3 37370000000100", // field 3 check digit
                "00190.50095 40144.816069 06809.350314 4 37370000000100", // general check digit
                "00190.50095 40144.816069 06809.350314 3 3737000000010", // 46 digits
                "00190.50095 40144.816069 06809.350314 3 3737000000010A"
            })
    void shouldRejectInconsistentPrintedLines(String line) {
        assertThatThrownBy(() -> SlipCode.fromDigitableLine(line)).isInstanceOf(SlipRuleViolation.class);
    }

    @Test
    void shouldRejectALineThatDoesNotMatchTheBarcode() {
        assertThatThrownBy(() -> new SlipCode(MANUAL_BARCODE, MANUAL_LINE.replace(" 3 ", " 4 ")))
                .isInstanceOf(SlipRuleViolation.class)
                .hasMessageNotContaining(MANUAL_BARCODE);
    }
}
