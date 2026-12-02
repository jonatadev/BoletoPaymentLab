package org.example.samplemicroservice.boleto.slip;

/** Bank-specific part of a collection slip: the 25-digit free field and the displayed nosso número. */
public interface BankStrategy {
    String bankCode();

    BankFields fields(CollectionTitle title);

    record BankFields(String freeField, String ourNumberDisplay) {
        public BankFields {
            SlipRuleViolation.digits(freeField, 25, "freeField");
        }
    }
}
