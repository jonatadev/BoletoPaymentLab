package org.example.samplemicroservice.boleto.document;

import static org.example.samplemicroservice.boleto.document.SlipGeometry.points;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.example.samplemicroservice.boleto.slip.SlipRuleViolation;

/** Draws in millimetres from the top left of the sheet. Text that does not fit is rejected, never truncated. */
final class MillimetreCanvas {
    private static final double LINE_SPACING = 1.2;

    /** Mitred outlines would leave spikes on curved glyphs. */
    private static final int ROUND_JOIN = 1;

    private final PDPageContentStream content;
    private final PDFont font;

    MillimetreCanvas(PDPageContentStream content, PDFont font) {
        this.content = content;
        this.font = font;
    }

    void line(double x1, double y1, double x2, double y2, double thickness) throws IOException {
        content.setLineWidth(points(thickness));
        content.moveTo(points(x1), fromTop(y1));
        content.lineTo(points(x2), fromTop(y2));
        content.stroke();
    }

    void dottedLine(double x1, double x2, double y) throws IOException {
        content.setLineDashPattern(new float[] {points(0.5), points(1)}, 0);
        line(x1, y, x2, y, 0.2);
        content.setLineDashPattern(new float[0], 0);
    }

    void bar(double x, double top, double width, double height) throws IOException {
        content.addRect(points(x), fromTop(top + height), points(width), points(height));
        content.fill();
    }

    /** Writes one line at the baseline. A positive outline emboldens the glyphs. */
    void text(String text, double x, double baseline, double size, double outline) throws IOException {
        content.beginText();
        content.setFont(font, points(size));
        if (outline > 0) {
            content.setLineWidth(points(outline));
            content.setLineJoinStyle(ROUND_JOIN);
            content.setRenderingMode(RenderingMode.FILL_STROKE);
            content.setCharacterSpacing(points(outline / 2));
        }
        content.newLineAtOffset(points(x), fromTop(baseline));
        content.showText(text);
        if (outline > 0) {
            content.setRenderingMode(RenderingMode.FILL);
            content.setCharacterSpacing(0);
        }
        content.endText();
    }

    void rightAligned(String field, String text, double left, double right, double baseline, double size)
            throws IOException {
        var width = width(text, size, field);
        if (width > right - left) {
            throw new SlipRuleViolation(field, "does not fit its printed cell");
        }
        text(text, right - width, baseline, size, 0);
    }

    /** Wraps paragraphs at spaces within the width and rejects content beyond the available lines. */
    void wrapped(String field, String text, double x, double baseline, double width, int maxLines, double size)
            throws IOException {
        var lines = new ArrayList<String>();
        for (var paragraph : text.split("\\R")) {
            lines.addAll(wrap(field, paragraph.strip(), width, size));
        }
        if (lines.size() > maxLines) {
            throw new SlipRuleViolation(field, "does not fit its printed cell");
        }
        for (var index = 0; index < lines.size(); index++) {
            if (!lines.get(index).isEmpty()) {
                text(lines.get(index), x, baseline + index * size * LINE_SPACING, size, 0);
            }
        }
    }

    private List<String> wrap(String field, String paragraph, double width, double size) throws IOException {
        var lines = new ArrayList<String>();
        var current = "";
        for (var word : paragraph.split(" +")) {
            var candidate = current.isEmpty() ? word : current + " " + word;
            if (width(candidate, size, field) > width) {
                if (current.isEmpty() || width(word, size, field) > width) {
                    throw new SlipRuleViolation(field, "does not fit its printed cell");
                }
                lines.add(current);
                current = word;
            } else {
                current = candidate;
            }
        }
        lines.add(current);
        return lines;
    }

    private double width(String text, double size, String field) throws IOException {
        try {
            return font.getStringWidth(text) / 1000 * size;
        } catch (IllegalArgumentException missingGlyph) {
            // The PDFBox message quotes the character, so it is not kept as the cause.
            throw new SlipRuleViolation(field, "has a character the embedded font cannot print");
        }
    }

    private static float fromTop(double y) {
        return points(SlipGeometry.PAGE_HEIGHT - y);
    }
}
