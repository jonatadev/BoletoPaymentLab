package org.example.samplemicroservice.boleto.slip;

/** Synthetic beneficiary or payer with the identification the slip must print. */
public record Party(String name, TaxId taxId, String address, String city, String state, String postalCode) {
    public Party {
        name = SlipRuleViolation.text(name, "name");
        address = SlipRuleViolation.text(address, "address");
        city = SlipRuleViolation.text(city, "city");
        if (taxId == null) {
            throw new SlipRuleViolation("taxId", "is required");
        }
        if (state == null || !state.matches("[A-Z]{2}")) {
            throw new SlipRuleViolation("state", "must have two uppercase letters");
        }
        SlipRuleViolation.digits(postalCode, 8, "postalCode");
    }
}
