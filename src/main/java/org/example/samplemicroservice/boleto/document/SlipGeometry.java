package org.example.samplemicroservice.boleto.document;

/**
 * Printed measurements in millimetres from the top left of the sheet (PDF_LAYOUT). Values named after a manual rule
 * are constrained by it. The others are engineering choices.
 */
final class SlipGeometry {
    static final double PAGE_WIDTH = 210;
    static final double PAGE_HEIGHT = 297;
    static final double LEFT = 10;
    static final double WIDTH = 190;
    static final double RIGHT = LEFT + WIDTH;

    static final double RECEIPT_TOP = 14;
    static final double SLIP_HEIGHT = 100;
    static final double SLIP_TOP = PAGE_HEIGHT - 10 - SLIP_HEIGHT;
    static final double CUT_LINE = SLIP_TOP - 4;

    static final double HEADER_HEIGHT = 9;
    static final double BANK_CODE_LEFT = LEFT + 25.5;
    static final double BANK_CODE_RIGHT = LEFT + 45;
    static final double AMOUNTS_LEFT = LEFT + 138;

    static final double BARCODE_WIDTH = 103;
    static final double BARCODE_HEIGHT = 13;
    static final double BARCODE_LEFT = LEFT + 6;
    static final double BARCODE_TOP = SLIP_TOP + SLIP_HEIGHT - 13 - BARCODE_HEIGHT / 2;

    /** Em sizes whose digits reach the required ink height: 5 mm with a 1.2 mm stroke, and 3.5 to 4.5 mm. */
    static final double BANK_CODE_SIZE = 6.2;

    static final double BANK_CODE_OUTLINE = 0.69;
    static final double LINE_SIZE = 5.1;

    static final double LABEL_SIZE = 1.9;
    static final double VALUE_SIZE = 2.8;
    static final double NOTICE_SIZE = 3.8;
    static final double NOTICE_OUTLINE = 0.12;

    private SlipGeometry() {}

    static float points(double millimetres) {
        return (float) (millimetres * 72 / 25.4);
    }
}
