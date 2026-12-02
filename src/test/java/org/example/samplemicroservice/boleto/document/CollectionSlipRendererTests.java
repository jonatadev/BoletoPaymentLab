package org.example.samplemicroservice.boleto.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.oned.ITFReader;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.PDFTextStripperByArea;
import org.example.samplemicroservice.boleto.slip.BancoDoBrasilStrategy;
import org.example.samplemicroservice.boleto.slip.CollectionTitle;
import org.example.samplemicroservice.boleto.slip.DocumentTerms;
import org.example.samplemicroservice.boleto.slip.Guarantor;
import org.example.samplemicroservice.boleto.slip.NominalAmount;
import org.example.samplemicroservice.boleto.slip.Party;
import org.example.samplemicroservice.boleto.slip.SlipCode;
import org.example.samplemicroservice.boleto.slip.SlipDocument;
import org.example.samplemicroservice.boleto.slip.SlipRuleViolation;
import org.example.samplemicroservice.boleto.slip.TaxId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Scenario T5 and the automated part of T6. Parties are fictional; identifiers come from the Annex V example. */
class CollectionSlipRendererTests {
    private static final String MANUAL_BARCODE = "00193373700000001000500940144816060680935031";
    private static final String MANUAL_LINE = "00190.50095 40144.816069 06809.350314 3 37370000000100";
    private static final String NOTICE = "SEM VALOR PARA PAGAMENTO — AMBIENTE DE TESTES";
    private static final int DPI = 600;

    /** Sheet coordinates in millimetres stated by PDF_LAYOUT: a 190 x 100 mm slip, 10 mm from left and bottom. */
    private static final double SLIP_LEFT = 10;

    private static final double SLIP_TOP = 187;
    private static final double SLIP_BOTTOM = 287;

    private final CollectionSlipRenderer renderer = new CollectionSlipRenderer();

    @Test
    void t5ShouldRenderOneA4PageWithAnEmbeddedFont() throws IOException {
        try (var document = Loader.loadPDF(renderer.render(manualExample()))) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            var page = document.getPage(0);
            assertThat(page.getMediaBox().getWidth() * 25.4 / 72).isCloseTo(210, within(0.1));
            assertThat(page.getMediaBox().getHeight() * 25.4 / 72).isCloseTo(297, within(0.1));
            for (var name : page.getResources().getFontNames()) {
                assertThat(page.getResources().getFont(name).isEmbedded()).isTrue();
            }
        }
    }

    @Test
    void t5ShouldPrintTheTermsAndTheNoticeOnBothCopies() throws IOException {
        try (var document = Loader.loadPDF(renderer.render(manualExample()))) {
            for (var copy : new String[] {copyText(document, 0, 183), copyText(document, 183, 297)}) {
                assertThat(copy)
                        .contains(NOTICE, "Banco do Brasil SA", "001-9", MANUAL_LINE)
                        .contains("05009401448-1", "1606-3 / 06809350-0", "LAB-001", "31/12/2007", "1,00")
                        .contains("Beneficiário de Teste - 00.000.000/0000-00", "Pagador de Teste - 000.000.000-00")
                        .contains("Rua de Teste, 2", "Cidade Modelo - SP - CEP 00000-000");
            }
            assertThat(copyText(document, 0, 183)).contains("Recibo do Pagador", "Rua de Teste, 1");
            assertThat(copyText(document, 183, 297))
                    .contains("Pagável em qualquer banco", "Ficha de Compensação", "Documento de demonstração.");
        }
    }

    @Test
    void t5ShouldPrintALineThatRebuildsTheScannedBarcode() throws Exception {
        try (var document = Loader.loadPDF(renderer.render(manualExample()))) {
            var line =
                    Pattern.compile("\\d{5}\\.\\d{5} \\d{5}\\.\\d{6} \\d{5}\\.\\d{6} \\d \\d{14}")
                            .matcher(new PDFTextStripper().getText(document));
            assertThat(line.find()).isTrue();
            var scanned = scan(raster(document, 300));

            assertThat(scanned).isEqualTo(MANUAL_BARCODE);
            assertThat(SlipCode.fromDigitableLine(line.group()).barcode()).isEqualTo(scanned);
        }
    }

    @Test
    void t5ShouldRespectTheManualMeasurements() throws IOException {
        try (var document = Loader.loadPDF(renderer.render(manualExample()))) {
            var image = raster(document, DPI);

            var bars = ink(image, SLIP_LEFT, SLIP_TOP + 79.5, 130, SLIP_BOTTOM);
            assertThat(bars.width).isCloseTo(103, within(0.2));
            assertThat(bars.height).isCloseTo(13, within(0.2));
            assertThat(bars.left - SLIP_LEFT).isGreaterThanOrEqualTo(5);
            assertThat(SLIP_BOTTOM - (bars.top + bars.height / 2)).isGreaterThanOrEqualTo(12);

            for (var top : new double[] {14, SLIP_TOP}) {
                assertThat(ink(image, 36.2, top, 54.5, top + 8.5).height).isCloseTo(5, within(0.15));
                assertThat(ink(image, 55.5, top, 200, top + 8.5).height).isBetween(3.5, 4.5);
            }
        }
    }

    @Test
    void t6ShouldFitAccentedNamesMaximumAmountAndGuarantor() throws Exception {
        var longName = "Associação Fictícia de Comércio, Indústria e Inovação São João do Coração Português Ltda";
        var slip =
                SlipDocument.of(
                        title(LocalDate.of(2026, 12, 15), "99999999.99"),
                        new BancoDoBrasilStrategy(),
                        new DocumentTerms(
                                "LAB-001",
                                "DM",
                                LocalDate.of(2026, 12, 1),
                                LocalDate.of(2026, 12, 2),
                                "Não receber após o vencimento.\nJuros e multa fictícios.\nDúvidas: fale com o laboratório."),
                        party(longName, "00000000000000", "Avenida Ação, 1000 - Bloco Ímpar - Vila União"),
                        party(longName, "00000000000", "Praça Três Irmãos, 22 - Conceição"),
                        new Guarantor("Avalista Fictício Açaí", new TaxId("00000000000")));

        var pdf = renderer.render(slip);

        try (var document = Loader.loadPDF(pdf)) {
            for (var copy : new String[] {copyText(document, 0, 183), copyText(document, 183, 297)}) {
                assertThat(copy).contains("99.999.999,99", "Avalista Fictício Açaí", "Praça Três Irmãos", NOTICE);
            }
            assertThat(copyText(document, 183, 297)).contains("Dúvidas: fale com o laboratório.");
            assertThat(scan(raster(document, 300))).isEqualTo(slip.code().barcode());
        }
        // Local demonstration for visual and printed review. The build directory is not versioned.
        var demo = Path.of("build", "demo", "bb-slip.pdf");
        Files.createDirectories(demo.getParent());
        Files.write(demo, pdf);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "one\ntwo\nthree\nfour",
                "WWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWW",
                "Unprintable 漢字"
            })
    void t6ShouldRejectContentThatCannotBePrintedInFull(String instructions) {
        var slip = example(terms(instructions), "Pagador de Teste");

        assertThatThrownBy(() -> renderer.render(slip))
                .isInstanceOfSatisfying(
                        SlipRuleViolation.class,
                        violation -> {
                            assertThat(violation.field()).isEqualTo("instructions");
                            assertThat(violation).hasMessageNotContaining(instructions).hasNoCause();
                        });
    }

    @Test
    void t6ShouldRejectANameWiderThanItsCell() {
        var slip = example(terms(""), "Nome Fictício ".repeat(20));

        assertThatThrownBy(() -> renderer.render(slip))
                .isInstanceOfSatisfying(
                        SlipRuleViolation.class, violation -> assertThat(violation.field()).isEqualTo("payer.name"));
    }

    private static SlipDocument manualExample() {
        return example(terms("Documento de demonstração."), "Pagador de Teste");
    }

    private static SlipDocument example(DocumentTerms terms, String payer) {
        return SlipDocument.of(
                title(LocalDate.of(2007, 12, 31), "1.00"),
                new BancoDoBrasilStrategy(),
                terms,
                party("Beneficiário de Teste", "00000000000000", "Rua de Teste, 1"),
                party(payer, "00000000000", "Rua de Teste, 2"),
                null);
    }

    private static CollectionTitle title(LocalDate dueDate, String amount) {
        return new CollectionTitle(
                "001", "0500", "9401448", "1606", "06809350", "31", dueDate, new NominalAmount(new BigDecimal(amount)));
    }

    private static DocumentTerms terms(String instructions) {
        return new DocumentTerms("LAB-001", "DM", LocalDate.of(2007, 12, 1), LocalDate.of(2007, 12, 2), instructions);
    }

    private static Party party(String name, String taxId, String address) {
        return new Party(name, new TaxId(taxId), address, "Cidade Modelo", "SP", "00000000");
    }

    private static String copyText(PDDocument document, double top, double bottom) throws IOException {
        var stripper = new PDFTextStripperByArea();
        stripper.setSortByPosition(true);
        stripper.addRegion("copy", new Rectangle(0, (int) (top * 72 / 25.4), 596, (int) ((bottom - top) * 72 / 25.4)));
        stripper.extractRegions(document.getPage(0));
        return stripper.getTextForRegion("copy");
    }

    private static BufferedImage raster(PDDocument document, int dpi) throws IOException {
        return new PDFRenderer(document).renderImageWithDPI(0, dpi, ImageType.GRAY);
    }

    private static String scan(BufferedImage image) throws Exception {
        var pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        var source = new RGBLuminanceSource(image.getWidth(), image.getHeight(), pixels);
        var result =
                new ITFReader()
                        .decode(
                                new BinaryBitmap(new HybridBinarizer(source)),
                                Map.of(
                                        DecodeHintType.TRY_HARDER,
                                        true,
                                        DecodeHintType.ALLOWED_LENGTHS,
                                        new int[] {44}));
        assertThat(result.getBarcodeFormat()).isEqualTo(BarcodeFormat.ITF);
        return result.getText();
    }

    /** Bounding box, in millimetres, of the dark pixels inside a region of the rasterized sheet. */
    private static Ink ink(BufferedImage image, double left, double top, double right, double bottom) {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = -1;
        int maxY = -1;
        for (int y = pixel(top); y < pixel(bottom); y++) {
            for (int x = pixel(left); x < pixel(right); x++) {
                if ((image.getRGB(x, y) & 0xFF) < 128) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        assertThat(maxX).as("ink in region").isNotNegative();
        return new Ink(mm(minX), mm(minY), mm(maxX - minX + 1), mm(maxY - minY + 1));
    }

    private static int pixel(double millimetres) {
        return (int) Math.round(millimetres * DPI / 25.4);
    }

    private static double mm(int pixels) {
        return pixels * 25.4 / DPI;
    }

    private record Ink(double left, double top, double width, double height) {}
}
