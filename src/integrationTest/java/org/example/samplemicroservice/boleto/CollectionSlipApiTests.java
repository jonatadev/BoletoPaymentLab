package org.example.samplemicroservice.boleto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.samplemicroservice.boleto.document.CollectionSlipRenderer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Scenario T7 of specs/bb-collection-slip/TEST_PLAN.md. All parties are fictional. */
@SpringBootTest(properties = {"BPL_OPENAPI_ENABLED=false", "bpl.expiry.enabled=false"})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class CollectionSlipApiTests {
    private static final String NOTICE = "SEM VALOR PARA PAGAMENTO — AMBIENTE DE TESTES";
    private static final String MANUAL_LINE = "00190.50095 40144.816069 06809.350314 3 37370000000100";
    private static final String VALID =
            """
            {
              "bankCode": "001", "agreement": "0500", "sequence": "9401448",
              "branch": "1606", "account": "06809350", "portfolio": "31",
              "beneficiary": {"name": "Beneficiário de Teste", "taxId": "00000000000000",
                "address": "Rua de Teste, 1", "city": "Cidade Modelo", "state": "SP", "postalCode": "00000000"},
              "payer": {"name": "Pagador de Teste", "taxId": "00000000000",
                "address": "Rua de Teste, 2", "city": "Cidade Modelo", "state": "SP", "postalCode": "00000000"},
              "guarantor": {"name": "Avalista de Teste", "taxId": "00000000000"},
              "documentNumber": "LAB-001", "documentType": "DM", "documentDate": "2007-12-01",
              "processingDate": "2007-12-02", "dueDate": "2007-12-31", "amount": 1.00,
              "instructions": "Documento de demonstração."
            }
            """;
    private static IntegrationIdentity identity;

    @Autowired private MockMvc mvc;
    @Autowired private JdbcClient jdbc;
    @MockitoSpyBean private CollectionSlipRenderer renderer;

    @DynamicPropertySource
    static void identity(DynamicPropertyRegistry properties) throws Exception {
        identity = new IntegrationIdentity();
        properties.add("bpl.security.issuer", () -> IntegrationIdentity.ISSUER);
        properties.add("bpl.security.jwks", () -> identity.url() + "/jwks");
        properties.add("bpl.security.audience", () -> "boleto-api");
    }

    @AfterAll
    static void stopIdentity() {
        if (identity != null) {
            identity.close();
        }
    }

    @Test
    void t7ShouldReturnTheMarkedSpecimenWithoutSideEffects(CapturedOutput output) throws Exception {
        var before = storedRows();

        var pdf =
                send(VALID)
                        .andExpect(status().isOk())
                        .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                        .andExpect(header().string("Cache-Control", "no-store"))
                        .andExpect(
                                header().string(
                                                "Content-Disposition",
                                                "attachment; filename=\"boleto-demonstracao.pdf\""))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray();

        var text = text(pdf);
        assertThat(text.split(NOTICE, -1)).hasSize(3);
        assertThat(text).contains(MANUAL_LINE, "Pagador de Teste", "Beneficiário de Teste", "Avalista de Teste");
        assertThat(storedRows()).isEqualTo(before);
        assertThat(output.getAll())
                .contains("Boleto request completed")
                .doesNotContain("Pagador de Teste", "Beneficiário de Teste", "Rua de Teste", "00190.50095");
    }

    @Test
    void t7ShouldAcceptARequestWithoutOptionalFields() throws Exception {
        var json =
                VALID.replace("\"guarantor\": {\"name\": \"Avalista de Teste\", \"taxId\": \"00000000000\"},", "")
                        .replace("\"amount\": 1.00,", "\"amount\": 1.00")
                        .replace("\"instructions\": \"Documento de demonstração.\"", "");

        var pdf = send(json).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();

        assertThat(text(pdf)).contains(MANUAL_LINE).doesNotContain("Avalista de Teste", "Documento de demonstração.");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    "bankCode": "001"              | "bankCode": "999"                                | bankCode
                    "agreement": "0500"            | "agreement": "98765"                             | agreement
                    "sequence": "9401448"          | "sequence": "94014"                              | sequence
                    "sequence": "9401448",         | ''                                               | sequence
                    "branch": "1606"               | "branch": 1606                                   | branch
                    "name": "Pagador de Teste"     | "name": " "                                      | payer.name
                    "name": "Pagador de Teste"     | "name": "漢字"                                   | payer.name
                    "name": "Pagador de Teste",    | ''                                               | payer.name
                    "name": "Beneficiário de Teste", "taxId": "00000000000000" | "name": "B", "taxId": "987.654" | beneficiary.taxId
                    "name": "Avalista de Teste"    | "name": ""                                       | guarantor.name
                    "name": "Avalista de Teste"    | "name": "Avalista", "city": "Secreta"            | guarantor
                    "dueDate": "2007-12-31"        | "dueDate": "2007-02-30"                          | dueDate
                    "dueDate": "2007-12-31"        | "dueDate": "31/12/2007"                          | dueDate
                    "dueDate": "2007-12-31"        | "dueDate": "1999-12-31"                          | dueDate
                    "amount": 1.00                 | "amount": 1.001                                  | amount
                    "amount": 1.00                 | "amount": 0                                      | amount
                    "amount": 1.00                 | "amount": 100000000.00                           | amount
                    "amount": 1.00                 | "amount": 1e999999999                            | amount
                    "amount": 1.00                 | "amount": "1.00"                                 | amount
                    "instructions": "Documento de demonstração." | "instructions": "a\\nb\\nc\\nd"    | instructions
                    "instructions": "Documento de demonstração." | "barcode": "00193373700000001000500940144816060680935031" | request
                    """)
    void t7ShouldNameTheInvalidFieldWithoutItsValue(String valid, String invalid, String field) throws Exception {
        assertThat(VALID).contains(valid);

        var body =
                send(VALID.replace(valid, invalid))
                        .andExpect(status().isBadRequest())
                        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                        .andExpect(jsonPath("$.errors.length()").value(1))
                        .andExpect(jsonPath("$.errors[0].field").value(field))
                        .andExpect(jsonPath("$.errors[0].reason").isNotEmpty())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);

        assertThat(body)
                .doesNotContain("98765", "987.654", "Secreta", "漢字", "31/12/2007", "2007-02-30", "00193373", "1.001");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    { "bankCode":
                    { "bankCode": "001", "bankCode": "001" }
                    """)
    void t7ShouldRejectUnreadableJson(String json) throws Exception {
        send(json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void t7ShouldHideTheCauseOfARenderingFailure(CapturedOutput output) throws Exception {
        doThrow(new IOException("secret rendering detail")).when(renderer).render(any());

        var body =
                send(VALID)
                        .andExpect(status().isInternalServerError())
                        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.code").value("PDF_RENDER_FAILED"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).doesNotContain("secret");
        assertThat(output.getAll()).contains("PDF_RENDER_FAILED").doesNotContain("secret rendering detail");
    }

    @Test
    void t7ShouldKeepConcurrentDocumentsApart() throws Exception {
        var requests = new ArrayList<Callable<String>>();
        for (int index = 10; index < 26; index++) {
            var json = VALID.replace("Pagador de Teste", "Pagador Fictício " + index);
            requests.add(() ->
                    text(send(json).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()));
        }

        try (var pool = Executors.newFixedThreadPool(8)) {
            var results = pool.invokeAll(requests);
            for (int index = 0; index < results.size(); index++) {
                var names =
                        Pattern.compile("Pagador Fictício \\d+")
                                .matcher(results.get(index).get())
                                .results()
                                .map(MatchResult::group)
                                .distinct()
                                .toList();
                assertThat(names).containsExactly("Pagador Fictício " + (index + 10));
            }
        }
    }

    private ResultActions send(String json) throws Exception {
        return mvc.perform(
                post("/api/v1/boletos/pdf")
                        .header("Authorization", "Bearer " + identity.token("boletos:issue", "boleto-api"))
                        .accept(MediaType.APPLICATION_PDF)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json));
    }

    private List<Long> storedRows() {
        return List.of("boleto", "boleto_audit", "boleto_outbox", "idempotent_issuance").stream()
                .map(table -> jdbc.sql("select count(*) from " + table).query(Long.class).single())
                .toList();
    }

    private static String text(byte[] pdf) throws IOException {
        try (var document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            return new PDFTextStripper().getText(document);
        }
    }
}
