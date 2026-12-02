package org.example.samplemicroservice.boleto.slip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Scenario T8 (domain part): another bank's strategy is selectable without changing the BB rules. */
class BankStrategiesTests {
    private static final BankStrategy SECOND_BANK =
            new BankStrategy() {
                @Override
                public String bankCode() {
                    return "999";
                }

                @Override
                public BankFields fields(CollectionTitle title) {
                    return new BankFields("0".repeat(25), "test", "Test Bank", "999-0", "0000");
                }
            };

    @Test
    void t8ShouldSelectStrategiesByBankCode() {
        var strategies = new BankStrategies(List.of(new BancoDoBrasilStrategy(), SECOND_BANK));

        assertThat(strategies.forCode("001")).isInstanceOf(BancoDoBrasilStrategy.class);
        assertThat(strategies.forCode("999")).isSameAs(SECOND_BANK);
    }

    @Test
    void t8ShouldRejectUnknownBankCodes() {
        var strategies = new BankStrategies(List.of(new BancoDoBrasilStrategy()));

        assertThatThrownBy(() -> strategies.forCode("999")).isInstanceOf(SlipRuleViolation.class);
    }

    @Test
    void t8ShouldFailOnDuplicateRegistrations() {
        assertThatThrownBy(() -> new BankStrategies(List.of(new BancoDoBrasilStrategy(), new BancoDoBrasilStrategy())))
                .isInstanceOf(IllegalStateException.class);
    }
}
