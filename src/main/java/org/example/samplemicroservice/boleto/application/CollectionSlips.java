package org.example.samplemicroservice.boleto.application;

import java.io.IOException;
import org.example.samplemicroservice.boleto.document.CollectionSlipRenderer;
import org.example.samplemicroservice.boleto.slip.BankStrategies;
import org.example.samplemicroservice.boleto.slip.CollectionTitle;
import org.example.samplemicroservice.boleto.slip.DocumentTerms;
import org.example.samplemicroservice.boleto.slip.Guarantor;
import org.example.samplemicroservice.boleto.slip.Party;
import org.example.samplemicroservice.boleto.slip.SlipDocument;
import org.example.samplemicroservice.boleto.slip.SlipRuleViolation;
import org.springframework.stereotype.Service;

/** Stateless rendering of a synthetic collection slip. The guarantor is null when absent. */
@Service
public class CollectionSlips {
    private final BankStrategies banks;
    private final CollectionSlipRenderer renderer;
    private final BoletoTelemetry telemetry;

    CollectionSlips(BankStrategies banks, CollectionSlipRenderer renderer, BoletoTelemetry telemetry) {
        this.banks = banks;
        this.renderer = renderer;
        this.telemetry = telemetry;
    }

    public byte[] render(
            CollectionTitle title, DocumentTerms terms, Party beneficiary, Party payer, Guarantor guarantor) {
        var slip = SlipDocument.of(title, banks.forCode(title.bankCode()), terms, beneficiary, payer, guarantor);
        try {
            return telemetry.observe("slip.render", () -> renderer.render(slip));
        } catch (SlipRuleViolation violation) {
            // Content that cannot be printed in full is an input error, not a rendering failure.
            throw violation;
        } catch (IOException | IllegalArgumentException | IllegalStateException exception) {
            throw BoletoFailure.PDF_RENDER_FAILED.exception();
        }
    }
}
