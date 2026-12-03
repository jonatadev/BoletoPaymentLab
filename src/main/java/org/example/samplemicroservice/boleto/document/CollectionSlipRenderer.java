package org.example.samplemicroservice.boleto.document;

import static org.example.samplemicroservice.boleto.document.SlipGeometry.AMOUNTS_LEFT;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.BANK_CODE_LEFT;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.BANK_CODE_OUTLINE;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.BANK_CODE_RIGHT;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.BANK_CODE_SIZE;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.BARCODE_HEIGHT;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.BARCODE_LEFT;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.BARCODE_TOP;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.BARCODE_WIDTH;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.CUT_LINE;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.HEADER_HEIGHT;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.LABEL_SIZE;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.LEFT;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.LINE_SIZE;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.NOTICE_OUTLINE;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.NOTICE_SIZE;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.RECEIPT_TOP;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.RIGHT;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.SLIP_TOP;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.VALUE_SIZE;
import static org.example.samplemicroservice.boleto.document.SlipGeometry.WIDTH;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.example.samplemicroservice.boleto.slip.Guarantor;
import org.example.samplemicroservice.boleto.slip.Party;
import org.example.samplemicroservice.boleto.slip.SlipDocument;

/**
 * Draws the payer receipt (BB-PRINT Annex III) above the compensation slip (Annex I) on one A4 sheet. Both copies
 * always carry the test notice: the document is a specimen of an unregistered title and cannot be paid.
 */
public final class CollectionSlipRenderer {
    static final String NOTICE = "SEM VALOR PARA PAGAMENTO — AMBIENTE DE TESTES";

    private static final String FONT = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final double THIN = 0.15;
    private static final double THICK = 0.4;
    private static final double PADDING = 1;

    public byte[] render(SlipDocument slip) throws IOException {
        try (var document = new PDDocument();
                var output = new ByteArrayOutputStream()) {
            var page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (var content = new PDPageContentStream(document, page)) {
                var canvas = new MillimetreCanvas(content, embeddedFont(document));
                drawReceipt(canvas, slip);
                canvas.dottedLine(LEFT, RIGHT, CUT_LINE);
                drawSlip(canvas, slip);
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private static PDFont embeddedFont(PDDocument document) throws IOException {
        try (var font = PDDocument.class.getResourceAsStream(FONT)) {
            if (font == null) {
                throw new FileNotFoundException("Bundled slip font is missing");
            }
            return PDType0Font.load(document, font, true);
        }
    }

    private static void drawReceipt(MillimetreCanvas canvas, SlipDocument slip) throws IOException {
        var top = RECEIPT_TOP;
        canvas.rightAligned("label", "Recibo do Pagador", LEFT, RIGHT, top - 1, LABEL_SIZE);
        drawHeader(canvas, slip, top);

        var payer = top + HEADER_HEIGHT;
        label(canvas, "Nome do Pagador/CPF/CNPJ/Endereço", LEFT, payer);
        drawParty(canvas, "payer", slip.payer(), payer, WIDTH);
        drawGuarantor(canvas, slip.guarantor(), payer + 19, WIDTH);

        var values = payer + 25;
        rule(canvas, values);
        var cell = WIDTH / 5;
        cell(canvas, "ourNumber", "Nosso-Número", slip.bank().ourNumberDisplay(), LEFT, values, cell);
        cell(canvas, "documentNumber", "Nr. Documento", slip.terms().number(), LEFT + cell, values, cell);
        cell(canvas, "dueDate", "Data de Vencimento", date(slip.title().dueDate()), LEFT + 2 * cell, values, cell);
        cell(canvas, "amount", "Valor do Documento", money(slip), LEFT + 3 * cell, values, cell);
        cell(canvas, "amountPaid", "(=) Valor Pago", "", LEFT + 4 * cell, values, cell);

        var beneficiary = values + 7;
        rule(canvas, beneficiary);
        label(canvas, "Nome do Beneficiário/CPF/CNPJ/Endereço", LEFT, beneficiary);
        drawParty(canvas, "beneficiary", slip.beneficiary(), beneficiary, WIDTH);

        var footer = beneficiary + 20;
        rule(canvas, footer);
        var code = slip.bank().beneficiaryCodeDisplay();
        cell(canvas, "beneficiaryCode", "Agência/Código do Beneficiário", code, LEFT, footer, 80);
        label(canvas, "Autenticação Mecânica", AMOUNTS_LEFT, footer);
        canvas.text(NOTICE, LEFT + PADDING, footer + 15, NOTICE_SIZE, NOTICE_OUTLINE);
    }

    private static void drawSlip(MillimetreCanvas canvas, SlipDocument slip) throws IOException {
        var terms = slip.terms();
        var bank = slip.bank();
        var main = AMOUNTS_LEFT - LEFT;
        var amounts = RIGHT - AMOUNTS_LEFT;
        drawHeader(canvas, slip, SLIP_TOP);

        var place = SLIP_TOP + HEADER_HEIGHT;
        cell(canvas, "place", "Local de Pagamento", "Pagável em qualquer banco", LEFT, place, main);
        amount(canvas, "dueDate", "Data de Vencimento", date(slip.title().dueDate()), place);

        var beneficiary = place + 7;
        rule(canvas, beneficiary);
        label(canvas, "Nome do Beneficiário/CPF/CNPJ", LEFT, beneficiary);
        var identity = slip.beneficiary().name() + " - " + slip.beneficiary().taxId().formatted();
        canvas.wrapped("beneficiary", identity, LEFT + PADDING, beneficiary + 5.2, main - 2 * PADDING, 2, VALUE_SIZE);
        amount(canvas, "beneficiaryCode", "Agência/Código do Beneficiário", bank.beneficiaryCodeDisplay(), beneficiary);

        var dates = beneficiary + 9.5;
        rule(canvas, dates);
        cell(canvas, "documentDate", "Data do Documento", date(terms.documentDate()), LEFT, dates, 26);
        cell(canvas, "documentNumber", "Nr. Documento", terms.number(), LEFT + 26, dates, 38);
        cell(canvas, "documentType", "Espécie DOC", terms.type(), LEFT + 64, dates, 22);
        cell(canvas, "acceptance", "Aceite", "N", LEFT + 86, dates, 14);
        cell(canvas, "processingDate", "Data do Processamento", date(terms.processingDate()), LEFT + 100, dates, 38);
        amount(canvas, "ourNumber", "Nosso-Número", bank.ourNumberDisplay(), dates);

        var currency = dates + 7;
        rule(canvas, currency);
        cell(canvas, "bankUse", "Uso do Banco", "", LEFT, currency, 26);
        cell(canvas, "portfolio", "Carteira", slip.title().portfolio(), LEFT + 26, currency, 38);
        cell(canvas, "currency", "Espécie", "R$", LEFT + 64, currency, 22);
        cell(canvas, "quantity", "Quantidade", "", LEFT + 86, currency, 26);
        cell(canvas, "unitValue", "xValor", "", LEFT + 112, currency, 26);
        amount(canvas, "amount", "(=) Valor do Documento", money(slip), currency);

        var instructions = currency + 7;
        rule(canvas, instructions);
        label(canvas, "Informações de Responsabilidade do Beneficiário", LEFT, instructions);
        canvas.wrapped(
                "instructions",
                terms.instructions(),
                LEFT + PADDING,
                instructions + 5.2,
                main - 2 * PADDING,
                3,
                VALUE_SIZE);
        canvas.text(NOTICE, LEFT + PADDING, instructions + 18, NOTICE_SIZE, NOTICE_OUTLINE);
        amount(canvas, "discount", "(-) Desconto/Abatimento", "", instructions);
        canvas.line(AMOUNTS_LEFT, instructions + 6.5, RIGHT, instructions + 6.5, THIN);
        amount(canvas, "interest", "(+) Juros/Multa", "", instructions + 6.5);
        canvas.line(AMOUNTS_LEFT, instructions + 13, RIGHT, instructions + 13, THIN);
        amount(canvas, "amountCharged", "(=) Valor Cobrado", "", instructions + 13);

        var payer = instructions + 19.5;
        rule(canvas, payer);
        canvas.line(AMOUNTS_LEFT, place, AMOUNTS_LEFT, payer, THIN);
        label(canvas, "Nome do Pagador/CPF/CNPJ/Endereço", LEFT, payer);
        drawParty(canvas, "payer", slip.payer(), payer, WIDTH);
        drawGuarantor(canvas, slip.guarantor(), payer + 14.5, AMOUNTS_LEFT - LEFT);
        label(canvas, "Código de Baixa", AMOUNTS_LEFT, payer + 14.5);

        var footer = payer + 18.5;
        rule(canvas, footer);
        canvas.rightAligned(
                "label", "Autenticação Mecânica - Ficha de Compensação", LEFT, RIGHT, footer + 2.5, LABEL_SIZE);
        drawBarcode(canvas, slip.code().barcode());
    }

    private static void drawHeader(MillimetreCanvas canvas, SlipDocument slip, double top) throws IOException {
        var bottom = top + HEADER_HEIGHT;
        var baseline = bottom - 2;
        canvas.wrapped("bankName", slip.bank().bankName(), LEFT, baseline, BANK_CODE_LEFT - LEFT - PADDING, 1, 2.6);
        canvas.line(BANK_CODE_LEFT, top + 1, BANK_CODE_LEFT, bottom, THICK);
        canvas.text(slip.bank().printedBankCode(), BANK_CODE_LEFT + 1.5, baseline, BANK_CODE_SIZE, BANK_CODE_OUTLINE);
        canvas.line(BANK_CODE_RIGHT, top + 1, BANK_CODE_RIGHT, bottom, THICK);
        canvas.rightAligned("digitableLine", slip.code().digitableLine(), BANK_CODE_RIGHT, RIGHT, baseline, LINE_SIZE);
        canvas.line(LEFT, bottom, RIGHT, bottom, THICK);
    }

    private static void drawParty(MillimetreCanvas canvas, String field, Party party, double top, double width)
            throws IOException {
        var available = width - 2 * PADDING;
        var x = LEFT + PADDING;
        var identity = party.name() + " - " + party.taxId().formatted();
        var locality =
                party.city() + " - " + party.state() + " - CEP " + party.postalCode().replaceFirst("(.{5})", "$1-");
        canvas.wrapped(field + ".name", identity, x, top + 5.2, available, 1, VALUE_SIZE);
        canvas.wrapped(field + ".address", party.address(), x, top + 8.6, available, 1, VALUE_SIZE);
        canvas.wrapped(field + ".city", locality, x, top + 12, available, 1, VALUE_SIZE);
    }

    private static void drawGuarantor(MillimetreCanvas canvas, Guarantor guarantor, double top, double width)
            throws IOException {
        label(canvas, "Sacador/Avalista", LEFT, top);
        if (guarantor != null) {
            var identity = guarantor.name() + " - " + guarantor.taxId().formatted();
            canvas.wrapped("guarantor.name", identity, LEFT + 25, top + 2.4, width - 26, 1, VALUE_SIZE);
        }
    }

    private static void drawBarcode(MillimetreCanvas canvas, String barcode) throws IOException {
        var modules = ItfBars.modules(barcode);
        var module = BARCODE_WIDTH / ItfBars.total(modules);
        var x = BARCODE_LEFT;
        for (var index = 0; index < modules.length; index++) {
            var width = modules[index] * module;
            if (index % 2 == 0) {
                canvas.bar(x, BARCODE_TOP, width, BARCODE_HEIGHT);
            }
            x += width;
        }
    }

    private static void cell(
            MillimetreCanvas canvas, String field, String label, String value, double x, double top, double width)
            throws IOException {
        if (x > LEFT) {
            canvas.line(x, top, x, top + 7, THIN);
        }
        label(canvas, label, x, top);
        if (!value.isEmpty()) {
            canvas.wrapped(field, value, x + PADDING, top + 5.8, width - 2 * PADDING, 1, VALUE_SIZE);
        }
    }

    private static void amount(MillimetreCanvas canvas, String field, String label, String value, double top)
            throws IOException {
        label(canvas, label, AMOUNTS_LEFT, top);
        if (!value.isEmpty()) {
            canvas.rightAligned(field, value, AMOUNTS_LEFT + PADDING, RIGHT - PADDING, top + 5.8, VALUE_SIZE);
        }
    }

    private static void label(MillimetreCanvas canvas, String label, double x, double top) throws IOException {
        canvas.text(label, x + PADDING, top + 2.2, LABEL_SIZE, 0);
    }

    private static void rule(MillimetreCanvas canvas, double y) throws IOException {
        canvas.line(LEFT, y, RIGHT, y, THIN);
    }

    private static String date(LocalDate date) {
        return DATE.format(date);
    }

    private static String money(SlipDocument slip) {
        BigDecimal value = slip.title().amount().value();
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.of("pt", "BR"))).format(value);
    }
}
