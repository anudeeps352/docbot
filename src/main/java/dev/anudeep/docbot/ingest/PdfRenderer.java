package dev.anudeep.docbot.ingest;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/** Turns a PDF into an image the vision model accepts. Stage 1 sends only the first page. */
public final class PdfRenderer {

    /** 150 DPI: an A4 page becomes about 1240x1754 px, readable and well under the provider's limits. */
    static final int DPI = 150;

    private PdfRenderer() {}

    public static byte[] firstPageAsPng(byte[] pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            if (doc.getNumberOfPages() == 0) {
                throw new ExtractionException("PDF has no pages");
            }
            BufferedImage image = new PDFRenderer(doc).renderImageWithDPI(0, DPI, ImageType.RGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (InvalidPasswordException e) {
            throw new ExtractionException("PDF is password-protected");
        } catch (IOException e) {
            throw new ExtractionException("PDF could not be read");
        }
    }
}
