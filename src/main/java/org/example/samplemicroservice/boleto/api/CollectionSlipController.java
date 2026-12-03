package org.example.samplemicroservice.boleto.api;

import org.example.samplemicroservice.boleto.application.CollectionSlips;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Renders a marked bank-format specimen from the request alone. It neither reads nor stores boletos. */
@RestController
class CollectionSlipController {
    private final CollectionSlips slips;

    CollectionSlipController(CollectionSlips slips) {
        this.slips = slips;
    }

    @PostMapping(
            value = "/api/v1/boletos/pdf",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> render(@RequestBody JsonNode json) {
        var slip = CollectionSlipRequest.from(json);
        var pdf = slips.render(slip.title(), slip.terms(), slip.beneficiary(), slip.payer(), slip.guarantor());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("boleto-demonstracao.pdf").build().toString())
                .body(pdf);
    }
}
