package org.example.samplemicroservice.boleto.slip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Scenario T4: free-field slices of BB-PRINT Annexes VII–IX with synthetic identifiers, plus input limits. */
class BancoDoBrasilStrategyTests {
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 15);
    private static final NominalAmount AMOUNT = new NominalAmount(new BigDecimal("125.50"));

    private final BancoDoBrasilStrategy bb = new BancoDoBrasilStrategy();

    private static CollectionTitle title(String agreement, String sequence, String portfolio) {
        return new CollectionTitle("001", agreement, sequence, "0001", "00000123", portfolio, DUE_DATE, AMOUNT);
    }

    @Test
    void t4ShouldBuildTheFourDigitProfile() {
        var fields =
                bb.fields(new CollectionTitle("001", "0500", "9401448", "1606", "06809350", "31", DUE_DATE, AMOUNT));

        assertThat(fields.freeField()).isEqualTo("0500940144816060680935031");
        assertThat(fields.ourNumberDisplay()).isEqualTo("05009401448-1");
    }

    @Test
    void t4ShouldBuildTheSixDigitProfile() {
        var fields = bb.fields(title("123456", "00001", "17"));

        assertThat(fields.freeField()).isEqualTo("12345600001" + "0001" + "00000123" + "17");
        assertThat(fields.ourNumberDisplay()).startsWith("12345600001-");
    }

    @Test
    void t4ShouldBuildTheSevenDigitProfileWithoutBranchAccountOrDigit() {
        var fields = bb.fields(title("1234567", "0000000001", "17"));

        assertThat(fields.freeField()).isEqualTo("000000" + "1234567" + "0000000001" + "17");
        assertThat(fields.ourNumberDisplay()).isEqualTo("12345670000000001");
    }

    @ParameterizedTest
    @CsvSource({
        "0500,940144", // sequence too short for the four-digit profile
        "123456,000001", // sequence too long for the six-digit profile
        "1000000,0000000001", // seven digits must be above 1000000
        "12345,0000001", // unsupported agreement width
        "12345678,000000000", // legacy or unknown width
        "05A0,9401448" // non-numeric agreement
    })
    void t4ShouldRejectUnsupportedProfiles(String agreement, String sequence) {
        assertThatThrownBy(() -> bb.fields(title(agreement, sequence, "17"))).isInstanceOf(SlipRuleViolation.class);
    }

    @ParameterizedTest
    @CsvSource({
        "002,1606,06809350,31", // unsupported bank
        "001,160,06809350,31", // branch width
        "001,1606,6809350,31", // account width
        "001,1606,06809350,3", // portfolio width
        "001,'',06809350,31" // blank branch
    })
    void t4ShouldRejectWrongFieldWidths(String bank, String branch, String account, String portfolio) {
        assertThatThrownBy(() ->
                        bb.fields(
                                new CollectionTitle(
                                        bank, "0500", "9401448", branch, account, portfolio, DUE_DATE, AMOUNT)))
                .isInstanceOf(SlipRuleViolation.class);
    }

    @Test
    void t4ShouldRequireDueDateAndAmount() {
        assertThatThrownBy(() -> new CollectionTitle("001", "0500", "9401448", "1606", "06809350", "31", null, AMOUNT))
                .isInstanceOf(SlipRuleViolation.class);
        assertThatThrownBy(
                        () -> new CollectionTitle("001", "0500", "9401448", "1606", "06809350", "31", DUE_DATE, null))
                .isInstanceOf(SlipRuleViolation.class);
    }

    @ParameterizedTest
    @CsvSource({"0.01,0000000001", "99999999.99,9999999999", "125.5,0000012550"})
    void t4ShouldPadCentsToTenDigits(BigDecimal amount, String cents) {
        assertThat(new NominalAmount(amount).cents()).isEqualTo(cents);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "100000000.00"})
    void t4ShouldRejectAmountsOutsideTenDigitsOfCents(BigDecimal amount) {
        assertThatThrownBy(() -> new NominalAmount(amount)).isInstanceOf(SlipRuleViolation.class);
    }
}
