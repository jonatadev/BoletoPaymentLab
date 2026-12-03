package org.example.samplemicroservice.boleto.api;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.function.Function;
import org.example.samplemicroservice.boleto.slip.CollectionTitle;
import org.example.samplemicroservice.boleto.slip.DocumentTerms;
import org.example.samplemicroservice.boleto.slip.Guarantor;
import org.example.samplemicroservice.boleto.slip.NominalAmount;
import org.example.samplemicroservice.boleto.slip.Party;
import org.example.samplemicroservice.boleto.slip.SlipRuleViolation;
import org.example.samplemicroservice.boleto.slip.TaxId;
import tools.jackson.databind.JsonNode;

/**
 * Strict JSON input of the specimen operation. Unknown members are rejected, so a client cannot supply derived values
 * such as the barcode. Violations name known fields only and never repeat the submitted content.
 */
record CollectionSlipRequest(
        CollectionTitle title, DocumentTerms terms, Party beneficiary, Party payer, Guarantor guarantor) {
    private static final Set<String> FIELDS =
            Set.of(
                    "bankCode",
                    "agreement",
                    "sequence",
                    "branch",
                    "account",
                    "portfolio",
                    "beneficiary",
                    "payer",
                    "guarantor",
                    "documentNumber",
                    "documentType",
                    "documentDate",
                    "processingDate",
                    "dueDate",
                    "amount",
                    "instructions");
    private static final Set<String> PARTY_FIELDS = Set.of("name", "taxId", "address", "city", "state", "postalCode");
    private static final Set<String> GUARANTOR_FIELDS = Set.of("name", "taxId");

    static CollectionSlipRequest from(JsonNode json) {
        requireObject(json, FIELDS, "request");
        var title =
                new CollectionTitle(
                        text(json, "bankCode"),
                        text(json, "agreement"),
                        text(json, "sequence"),
                        text(json, "branch"),
                        text(json, "account"),
                        text(json, "portfolio"),
                        date(json, "dueDate"),
                        amount(json));
        var terms =
                new DocumentTerms(
                        text(json, "documentNumber"),
                        text(json, "documentType"),
                        date(json, "documentDate"),
                        date(json, "processingDate"),
                        json.has("instructions") ? text(json, "instructions") : "");
        return new CollectionSlipRequest(
                title,
                terms,
                nested(json, "beneficiary", PARTY_FIELDS, CollectionSlipRequest::party),
                nested(json, "payer", PARTY_FIELDS, CollectionSlipRequest::party),
                json.has("guarantor")
                        ? nested(json, "guarantor", GUARANTOR_FIELDS, CollectionSlipRequest::guarantor)
                        : null);
    }

    private static Party party(JsonNode json) {
        return new Party(
                text(json, "name"),
                new TaxId(text(json, "taxId")),
                text(json, "address"),
                text(json, "city"),
                text(json, "state"),
                text(json, "postalCode"));
    }

    private static Guarantor guarantor(JsonNode json) {
        return new Guarantor(text(json, "name"), new TaxId(text(json, "taxId")));
    }

    private static <T> T nested(JsonNode json, String field, Set<String> allowed, Function<JsonNode, T> reader) {
        var node = json.path(field);
        requireObject(node, allowed, field);
        try {
            return reader.apply(node);
        } catch (SlipRuleViolation violation) {
            throw violation.within(field);
        }
    }

    private static void requireObject(JsonNode json, Set<String> allowed, String field) {
        if (!json.isObject()) {
            throw new SlipRuleViolation(field, "must be a JSON object");
        }
        if (!allowed.containsAll(json.propertyNames())) {
            throw new SlipRuleViolation(field, "has an unsupported member");
        }
    }

    private static String text(JsonNode json, String field) {
        var value = json.path(field);
        if (!value.isString()) {
            throw new SlipRuleViolation(field, "must be a JSON string");
        }
        return value.stringValue();
    }

    private static NominalAmount amount(JsonNode json) {
        var value = json.path("amount");
        if (!value.isNumber()) {
            throw new SlipRuleViolation("amount", "must be a JSON number");
        }
        return new NominalAmount(value.decimalValue());
    }

    private static LocalDate date(JsonNode json, String field) {
        var value = text(json, field);
        if (value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            try {
                return LocalDate.parse(value);
            } catch (DateTimeParseException impossibleDate) {
                // Reported below. The parser message quotes the submitted value.
            }
        }
        throw new SlipRuleViolation(field, "must be a calendar date formatted as YYYY-MM-DD");
    }
}
