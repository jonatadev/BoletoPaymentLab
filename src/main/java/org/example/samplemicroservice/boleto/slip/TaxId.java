package org.example.samplemicroservice.boleto.slip;

/** Synthetic CPF or CNPJ, validated for shape only. Check digits are deliberately not verified. */
public record TaxId(String value) {
    public TaxId {
        if (value == null || !value.matches("[0-9]{11}|[0-9A-Z]{12}[0-9]{2}")) {
            throw new SlipRuleViolation("taxId", "must have the shape of a CPF or CNPJ without punctuation");
        }
    }

    public String formatted() {
        return value.length() == 11
                ? value.replaceFirst("(.{3})(.{3})(.{3})(.{2})", "$1.$2.$3-$4")
                : value.replaceFirst("(.{2})(.{3})(.{3})(.{4})(.{2})", "$1.$2.$3/$4-$5");
    }
}
