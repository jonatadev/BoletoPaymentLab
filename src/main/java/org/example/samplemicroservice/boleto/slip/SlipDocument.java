package org.example.samplemicroservice.boleto.slip;

import org.example.samplemicroservice.boleto.slip.BankStrategy.BankFields;

/**
 * Everything a renderer needs for one specimen. The barcode and line derive from the title and bank fields that are
 * printed, so a renderer never applies bank rules. The guarantor is null when absent.
 */
public record SlipDocument(
        CollectionTitle title,
        BankFields bank,
        DocumentTerms terms,
        Party beneficiary,
        Party payer,
        Guarantor guarantor) {
    public SlipDocument {
        required(title, "title");
        required(bank, "bank");
        required(terms, "terms");
        required(beneficiary, "beneficiary");
        required(payer, "payer");
    }

    public static SlipDocument of(
            CollectionTitle title,
            BankStrategy strategy,
            DocumentTerms terms,
            Party beneficiary,
            Party payer,
            Guarantor guarantor) {
        return new SlipDocument(title, strategy.fields(title), terms, beneficiary, payer, guarantor);
    }

    public SlipCode code() {
        return SlipCode.encode(title, bank);
    }

    private static void required(Object value, String field) {
        if (value == null) {
            throw new SlipRuleViolation(field, "is required");
        }
    }
}
