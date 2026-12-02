package org.example.samplemicroservice.boleto.slip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Scenario T4: required party and document fields with synthetic identifiers. */
class SlipDocumentTests {
    private static final TaxId TAX_ID = new TaxId("00000000000");
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

    @ParameterizedTest
    @CsvSource({"00000000000,000.000.000-00", "00000000000000,00.000.000/0000-00", "TESTE000000000,TE.STE.000/0000-00"})
    void t4ShouldFormatSyntheticTaxIds(String value, String expected) {
        assertThat(new TaxId(value).formatted()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0000000000", "000.000.000-00", "TESTE00000000A", "teste000000000"})
    void t4ShouldRejectOtherTaxIdShapes(String value) {
        assertThatThrownBy(() -> new TaxId(value)).isInstanceOf(SlipRuleViolation.class);
    }

    @ParameterizedTest
    @CsvSource({
        "' ',Rua,Cidade,SP,00000000,name",
        "Nome,' ',Cidade,SP,00000000,address",
        "Nome,Rua,' ',SP,00000000,city",
        "Nome,Rua,Cidade,sp,00000000,state",
        "Nome,Rua,Cidade,SP,00000-000,postalCode"
    })
    void t4ShouldNameTheInvalidPartyField(
            String name, String address, String city, String state, String postalCode, String field) {
        assertThatThrownBy(() -> new Party(name, TAX_ID, address, city, state, postalCode))
                .isInstanceOfSatisfying(
                        SlipRuleViolation.class, violation -> assertThat(violation.field()).isEqualTo(field));
    }

    @Test
    void t4ShouldRejectMissingDocumentTerms() {
        assertThatThrownBy(() -> new DocumentTerms(" ", "DM", DATE, DATE, "")).isInstanceOf(SlipRuleViolation.class);
        assertThatThrownBy(() -> new DocumentTerms("1", null, DATE, DATE, "")).isInstanceOf(SlipRuleViolation.class);
        assertThatThrownBy(() -> new DocumentTerms("1", "DM", null, DATE, "")).isInstanceOf(SlipRuleViolation.class);
        assertThatThrownBy(() -> new DocumentTerms("1", "DM", DATE, null, "")).isInstanceOf(SlipRuleViolation.class);
    }
}
