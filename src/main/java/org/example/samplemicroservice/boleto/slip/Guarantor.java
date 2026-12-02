package org.example.samplemicroservice.boleto.slip;

/** Synthetic sacador/avalista, printed only when present. */
public record Guarantor(String name, TaxId taxId) {
    public Guarantor {
        name = SlipRuleViolation.text(name, "guarantor");
        if (taxId == null) {
            throw new SlipRuleViolation("taxId", "is required");
        }
    }
}
