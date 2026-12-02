package org.example.samplemicroservice.boleto.slip;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Selects a strategy by bank code. Duplicate registrations fail at construction; unknown codes are rejected. */
public final class BankStrategies {
    private final Map<String, BankStrategy> byCode;

    public BankStrategies(Collection<? extends BankStrategy> strategies) {
        this.byCode =
                strategies.stream()
                        .collect(
                                Collectors.toUnmodifiableMap(
                                        BankStrategy::bankCode,
                                        Function.identity(),
                                        (first, second) -> {
                                            throw new IllegalStateException(
                                                    "Duplicate bank strategy for code " + first.bankCode());
                                        }));
    }

    public BankStrategy forCode(String bankCode) {
        var strategy = byCode.get(bankCode);
        if (strategy == null) {
            throw new SlipRuleViolation("bankCode", "is not supported");
        }
        return strategy;
    }
}
