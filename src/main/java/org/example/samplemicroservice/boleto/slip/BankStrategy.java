package org.example.samplemicroservice.boleto.slip;

/** Bank-specific part of a collection slip: the 25-digit free field and the identifiers it prints. */
public interface BankStrategy {
    String bankCode();

    BankFields fields(CollectionTitle title);

    record BankFields(
            String freeField,
            String ourNumberDisplay,
            String bankName,
            String printedBankCode,
            String beneficiaryCodeDisplay) {
        public BankFields {
            SlipRuleViolation.digits(freeField, 25, "freeField");
        }
    }
}
