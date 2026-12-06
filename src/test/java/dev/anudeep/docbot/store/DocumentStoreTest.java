package dev.anudeep.docbot.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

/** Runs against a real SQLite file with the real schema. All data is synthetic. */
@SpringBootTest
@TestPropertySource(properties = "docbot.db.path=target/test-docbot.db")
class DocumentStoreTest {

    @Autowired DocumentStore store;
    @Autowired JdbcClient jdbc;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM doc_fields").update();
        jdbc.sql("DELETE FROM documents").update();
        jdbc.sql("DELETE FROM agent_runs").update();
    }

    private static Document doc(String driveId, String type, String title, String summary) {
        return Document.unsaved(driveId, driveId + ".jpg", "image/jpeg", "2026-01-01T00:00:00Z",
                type, title, summary, null, "vision", "high");
    }

    @Test
    void upsertInsertsAndReadsBack() {
        long id = store.upsert(doc("f1", "pan", "PAN card", "Synthetic PAN card"),
                List.of(new DocField("doc_number", "ABCDE1234F", true), new DocField("holder_name", "Test User", null)));

        Document saved = store.findById(id).orElseThrow();
        assertThat(saved.driveFileId()).isEqualTo("f1");
        assertThat(saved.docType()).isEqualTo("pan");
        assertThat(saved.createdAt()).isNotNull();
        assertThat(store.findByDriveFileId("f1")).contains(saved);
        assertThat(store.fieldsOf(id)).containsExactly(
                new DocField("doc_number", "ABCDE1234F", true), new DocField("holder_name", "Test User", null));
    }

    @Test
    void upsertSameDriveFileUpdatesRowAndReplacesFields() {
        long first = store.upsert(doc("f1", "other", "Unknown", null), List.of(new DocField("a", "1", false)));
        long second = store.upsert(doc("f1", "pan", "PAN card", null), List.of(new DocField("b", "2", true)));

        assertThat(second).isEqualTo(first);
        assertThat(store.findById(first).orElseThrow().docType()).isEqualTo("pan");
        assertThat(store.fieldsOf(first)).containsExactly(new DocField("b", "2", true));
    }

    @Test
    void deleteCascadesToFields() {
        long id = store.upsert(doc("f1", "pan", "PAN card", null), List.of(new DocField("a", "1", true)));
        store.delete(id);
        assertThat(store.findById(id)).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM doc_fields").query(Integer.class).single()).isZero();
    }

    @Test
    void searchRanksTitleMatchesAboveSummaryMatches() {
        long payslip = store.upsert(doc("f1", "payslip", "March payslip", "Salary slip, mentions PAN"), List.of());
        long pan = store.upsert(doc("f2", "pan", "PAN card", "Income tax PAN card"), List.of());
        store.upsert(doc("f3", "marksheet", "10th marksheet", "Board exam results"), List.of());

        List<SearchHit> hits = store.search("PAN card", null, 5);

        assertThat(hits).extracting(SearchHit::id).containsExactly(pan, payslip);
        assertThat(hits.get(0)).isEqualTo(new SearchHit(pan, "PAN card", "pan", "Income tax PAN card"));
    }

    @Test
    void searchMatchesFieldValuesAndFiltersByType() {
        long pan = store.upsert(doc("f1", "pan", "PAN card", null), List.of(new DocField("holder_name", "Ravi Kumar", null)));
        store.upsert(doc("f2", "payslip", "Payslip", null), List.of(new DocField("employee", "Ravi Kumar", null)));

        assertThat(store.search("ravi", "pan", 5)).extracting(SearchHit::id).containsExactly(pan);
        assertThat(store.search("ravi", null, 5)).hasSize(2);
        assertThat(store.search("", "pan", 5)).extracting(SearchHit::id).containsExactly(pan);
        assertThat(store.search("", null, 5)).isEmpty();
        assertThat(store.search("voter id", null, 5)).isEmpty();
    }

    @Test
    void searchRespectsLimit() {
        for (int i = 0; i < 7; i++) {
            store.upsert(doc("f" + i, "bill", "Electricity bill " + i, null), List.of());
        }
        assertThat(store.search("bill", null, 5)).hasSize(5);
    }

    @Test
    void savesAgentRun() {
        long id = store.saveAgentRun(new AgentRun("send my PAN", "[]", "Sent.", "deepseek-flash", 120, 15));
        assertThat(id).isPositive();
    }

    @Test
    void toStringDoesNotLeakContents() {
        Document d = Document.unsaved("f1", "pan.jpg", "image/jpeg", null, "pan", "PAN card", "secret summary",
                "SECRET TEXT", "vision", "high");
        assertThat(d.toString()).doesNotContain("SECRET TEXT", "secret summary");
        assertThat(new DocField("doc_number", "ABCDE1234F", true).toString()).doesNotContain("ABCDE1234F");
    }
}
