package dev.anudeep.docbot.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.anudeep.docbot.drive.DriveClient;
import dev.anudeep.docbot.store.Document;
import dev.anudeep.docbot.store.DocumentStore;
import dev.anudeep.docbot.telegram.OwnerChat;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@TestPropertySource(properties = "docbot.db.path=target/test-docbot.db")
class SendDocToolTest {

    @MockitoBean DriveClient drive;
    @MockitoBean OwnerChat chat;
    @Autowired SendDocTool tool;
    @Autowired DocumentStore store;
    @Autowired JdbcClient jdbc;

    long id;

    @BeforeEach
    void seed() {
        jdbc.sql("DELETE FROM doc_fields").update();
        jdbc.sql("DELETE FROM documents").update();
        id = store.upsert(Document.unsaved("drive-1", "PAN ABCDE1234F.jpg", "image/jpeg", null, "pan", "PAN card",
                null, null, "filename", "needs_review"), List.of());
    }

    @Test
    void downloadsFromDriveAndSendsToOwner() {
        when(chat.isConfigured()).thenReturn(true);
        when(drive.download("drive-1")).thenReturn(new byte[] {1, 2, 3});

        String result = tool.execute("{\"doc_id\": " + id + "}");

        verify(chat).sendDocument(new byte[] {1, 2, 3}, "PAN ABCDE1234F.jpg");
        assertThat(result).isEqualTo("{\"sent\":true,\"file_name\":\"PAN XXXXXX234F.jpg\"}");
    }

    @Test
    void unknownDocOrBadArgsAreErrors() {
        when(chat.isConfigured()).thenReturn(true);
        assertThat(tool.execute("{\"doc_id\": 99999}")).contains("error");
        assertThat(tool.execute("{}")).contains("error");
        verify(chat, never()).sendDocument(any(), anyString());
    }

    @Test
    void notConfiguredIsAnError() {
        when(chat.isConfigured()).thenReturn(false);
        assertThat(tool.execute("{\"doc_id\": " + id + "}")).contains("not configured");
        verify(drive, never()).download(anyString());
    }
}
