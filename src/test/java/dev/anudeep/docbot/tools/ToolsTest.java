package dev.anudeep.docbot.tools;

import static org.assertj.core.api.Assertions.assertThat;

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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** search_docs and get_doc_details against a real SQLite store with synthetic data. */
@SpringBootTest
@TestPropertySource(properties = "docbot.db.path=target/test-docbot.db")
class ToolsTest {

    @Autowired DocumentStore store;
    @Autowired JdbcClient jdbc;
    @Autowired SearchDocsTool search;
    @Autowired GetDocDetailsTool details;
    @Autowired ToolRegistry registry;

    long panId;
    long payslipId;

    @BeforeEach
    void seed() {
        jdbc.sql("DELETE FROM doc_fields").update();
        jdbc.sql("DELETE FROM documents").update();
        panId = store.upsert(Document.unsaved("f1", "pan.jpg", "image/jpeg", null, "pan", "PAN card",
                "PAN card ABCDE1234F of Test User", null, "vision", null),
                List.of(new DocField("doc_number", "ABCDE1234F", true), new DocField("holder_name", "Test User", null)));
        payslipId = store.upsert(Document.unsaved("f2", "slip.pdf", "application/pdf", null, "payslip",
                "March 2025 payslip", null, null, "vision", "needs_review"),
                List.of(new DocField("net_pay", "52000", null), new DocField("uan", "100200300400", null)));
    }

    private static JsonNode json(String s) {
        return JsonMapper.builder().build().readTree(s);
    }

    @Test
    void searchReturnsCompactMaskedHits() {
        JsonNode hits = json(search.execute("{\"query\": \"pan card\"}"));
        assertThat(hits.isArray()).isTrue();
        assertThat(hits).hasSize(1);
        JsonNode hit = hits.get(0);
        assertThat(hit.path("id").asLong()).isEqualTo(panId);
        assertThat(hit.path("doc_type").asString()).isEqualTo("pan");
        assertThat(hit.path("summary").asString()).isEqualTo("PAN card XXXXXX234F of Test User");
    }

    @Test
    void searchOmitsNullsAndFiltersByType() {
        JsonNode hits = json(search.execute("{\"query\": \"payslip\", \"doc_type\": \"PAYSLIP\"}"));
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).has("summary")).isFalse();
    }

    @Test
    void searchNothingFoundIsEmptyArray() {
        assertThat(search.execute("{\"query\": \"voter id\"}")).isEqualTo("[]");
    }

    @Test
    void searchBadArgumentsReturnErrors() {
        assertThat(json(search.execute("{}")).has("error")).isTrue();
        assertThat(json(search.execute("not json")).has("error")).isTrue();
        assertThat(json(search.execute("{\"query\": \"x\", \"doc_type\": \"ration\"}")).path("error").asString())
                .contains("unknown doc_type");
    }

    @Test
    void detailsMaskIdNumbersEverywhere() {
        JsonNode d = json(details.execute("{\"doc_id\": " + panId + "}"));
        assertThat(d.path("fields").path("doc_number").path("value").asString()).isEqualTo("XXXXXX234F");
        assertThat(d.path("fields").path("doc_number").path("valid").asBoolean()).isTrue();
        assertThat(d.path("fields").path("holder_name").has("valid")).isFalse();
        assertThat(d.has("confidence")).isFalse();
        assertThat(d.toString()).doesNotContain("ABCDE1234F");

        JsonNode slip = json(details.execute("{\"doc_id\": \"" + payslipId + "\"}"));
        assertThat(slip.path("fields").path("uan").path("value").asString()).isEqualTo("XXXXXXXX0400");
        assertThat(slip.path("fields").path("net_pay").path("value").asString()).isEqualTo("52000");
        assertThat(slip.path("confidence").asString()).isEqualTo("needs_review");
    }

    @Test
    void detailsBadArguments() {
        assertThat(json(details.execute("{\"doc_id\": 99999}")).path("error").asString()).contains("no document");
        assertThat(json(details.execute("{\"doc_id\": \"abc\"}")).has("error")).isTrue();
        assertThat(json(details.execute("[1]")).has("error")).isTrue();
    }

    @Test
    void registryExposesBothToolsWithValidSchemas() {
        assertThat(registry.find("search_docs")).containsSame(search);
        assertThat(registry.find("look_at_doc")).isEmpty();
        assertThat(registry.specs()).extracting(s -> s.name()).contains("search_docs", "get_doc_details", "send_doc");
        registry.specs().forEach(s -> assertThat(json(s.parametersSchema()).path("type").asString()).isEqualTo("object"));
    }
}
