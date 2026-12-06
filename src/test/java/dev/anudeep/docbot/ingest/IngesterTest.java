package dev.anudeep.docbot.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import dev.anudeep.docbot.drive.DriveClient;
import dev.anudeep.docbot.drive.DriveFile;
import dev.anudeep.docbot.ingest.Ingester.Outcome;
import dev.anudeep.docbot.llm.LlmClient;
import dev.anudeep.docbot.llm.LlmException;
import dev.anudeep.docbot.store.DocField;
import dev.anudeep.docbot.store.Document;
import dev.anudeep.docbot.store.DocumentStore;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Real SQLite store, fake Drive and LLM. All data is synthetic. */
@SpringBootTest
@TestPropertySource(properties = {"docbot.db.path=target/test-docbot.db", "docbot.privacy.local-only-types=aadhaar,pan,passport"})
class IngesterTest {

    private static final String PAN_REPLY = """
            {"doc_type":"payslip","title":"March payslip","holder_name":"Test User","doc_number":null,
             "issue_date":"2025-03-31","expiry_date":null,"summary":"Synthetic payslip.","other_fields":{"net_pay":"100"}}
            """;

    @MockitoBean DriveClient drive;
    @MockitoBean LlmClient llm;
    @Autowired Ingester ingester;
    @Autowired DocumentStore store;
    @Autowired JdbcClient jdbc;

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM doc_fields").update();
        jdbc.sql("DELETE FROM documents").update();
        when(llm.model()).thenReturn("fake-model");
    }

    private static DriveFile file(String id, String name, String mime) {
        return new DriveFile(id, name, mime, "2026-01-01T00:00:00.000Z", 3L);
    }

    @Test
    void extractsImageAndStoresFields() {
        DriveFile f = file("f1", "march_payslip.jpg", "image/jpeg");
        when(drive.listFolder()).thenReturn(List.of(f));
        when(drive.download("f1")).thenReturn(new byte[] {1, 2, 3});
        when(llm.extract(any(), eq("image/jpeg"), anyString())).thenReturn(PAN_REPLY);

        IngestReport report = ingester.ingestAll();

        assertThat(report.count(Outcome.INGESTED)).isEqualTo(1);
        Document d = store.findByDriveFileId("f1").orElseThrow();
        assertThat(d.docType()).isEqualTo("payslip");
        assertThat(d.extractor()).isEqualTo("vision:fake-model");
        assertThat(d.driveModified()).isEqualTo("2026-01-01T00:00:00.000Z");
        assertThat(store.fieldsOf(d.id())).contains(new DocField("net_pay", "100", null));
    }

    @Test
    void sensitiveNameIsNeverDownloadedOrSent() {
        DriveFile f = file("f1", "My PAN card.jpg", "image/jpeg");

        assertThat(ingester.ingest(f)).isEqualTo(Outcome.LOCAL_ONLY);

        verify(drive, never()).download(anyString());
        verify(llm, never()).extract(any(), anyString(), anyString());
        Document d = store.findByDriveFileId("f1").orElseThrow();
        assertThat(d.docType()).isEqualTo("pan");
        assertThat(d.title()).isEqualTo("PAN card");
        assertThat(d.confidence()).isEqualTo("needs_review");
        assertThat(d.extractor()).isEqualTo("filename");
    }

    @Test
    void pdfIsRenderedToPngBeforeTheVisionCall() throws Exception {
        DriveFile f = file("f1", "payslip.pdf", "application/pdf");
        when(drive.download("f1")).thenReturn(PdfFixtures.blankPdf(1));
        when(llm.extract(any(), eq("image/png"), anyString())).thenReturn(PAN_REPLY);

        assertThat(ingester.ingest(f)).isEqualTo(Outcome.INGESTED);
    }

    @Test
    void unchangedFileIsSkipped() {
        DriveFile f = file("f1", "bill.jpg", "image/jpeg");
        when(drive.download("f1")).thenReturn(new byte[] {1});
        when(llm.extract(any(), anyString(), anyString())).thenReturn(PAN_REPLY);
        ingester.ingest(f);

        assertThat(ingester.ingest(f)).isEqualTo(Outcome.UNCHANGED);
        verify(drive).download("f1"); // only the first time
    }

    @Test
    void unsupportedTypeIsSkipped() {
        assertThat(ingester.ingest(file("f1", "photo.heic", "image/heic"))).isEqualTo(Outcome.UNSUPPORTED);
        assertThat(ingester.ingest(file("f2", "notes", "application/vnd.google-apps.document"))).isEqualTo(Outcome.UNSUPPORTED);
        verifyNoInteractions(llm);
    }

    @Test
    void oneFailureDoesNotStopTheRun() {
        when(drive.listFolder()).thenReturn(List.of(file("bad", "a.jpg", "image/jpeg"), file("good", "b.jpg", "image/jpeg")));
        when(drive.download(anyString())).thenReturn(new byte[] {1});
        when(llm.extract(any(), anyString(), anyString()))
                .thenThrow(new LlmException("HTTP 500"))
                .thenReturn(PAN_REPLY);

        IngestReport report = ingester.ingestAll();

        assertThat(report.count(Outcome.FAILED)).isEqualTo(1);
        assertThat(report.count(Outcome.INGESTED)).isEqualTo(1);
        assertThat(store.findByDriveFileId("bad")).isEmpty();
    }

    @Test
    void unparseableReplyCountsAsFailure() {
        when(drive.download("f1")).thenReturn(new byte[] {1});
        when(llm.extract(any(), anyString(), anyString())).thenReturn("I cannot read this");

        assertThat(ingester.ingest(file("f1", "x.jpg", "image/jpeg"))).isEqualTo(Outcome.FAILED);
    }
}
