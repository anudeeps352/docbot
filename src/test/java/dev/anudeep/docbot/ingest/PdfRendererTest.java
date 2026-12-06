package dev.anudeep.docbot.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PdfRendererTest {

    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G'};

    @Test
    void rendersFirstPageToPng() throws Exception {
        byte[] png = PdfRenderer.firstPageAsPng(PdfFixtures.blankPdf(2));
        assertThat(png).startsWith(PNG_MAGIC);
    }

    @Test
    void passwordPdfFailsClearly() throws Exception {
        byte[] pdf = PdfFixtures.passwordPdf();
        assertThatThrownBy(() -> PdfRenderer.firstPageAsPng(pdf))
                .isInstanceOf(ExtractionException.class).hasMessageContaining("password");
    }

    @Test
    void garbageFails() {
        assertThatThrownBy(() -> PdfRenderer.firstPageAsPng(new byte[] {1, 2, 3}))
                .isInstanceOf(ExtractionException.class);
    }
}
