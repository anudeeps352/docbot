package dev.anudeep.docbot.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.anudeep.docbot.store.DocField;
import org.junit.jupiter.api.Test;

class ExtractionResultTest {

    @Test
    void parsesContractWithFencesAndNulls() {
        String reply = """
                ```json
                {"doc_type": "Payslip", "title": "March 2025 payslip", "holder_name": "Test User",
                 "doc_number": null, "issue_date": "2025-03-31", "expiry_date": null,
                 "summary": "Synthetic payslip.", "other_fields": {"employer": "Acme", "net_pay": 50000, "x": null}}
                ```
                """;

        ExtractionResult r = ExtractionResult.fromJson(reply);

        assertThat(r.docType()).isEqualTo("payslip");
        assertThat(r.docNumber()).isNull();
        assertThat(r.otherFields()).containsEntry("net_pay", "50000").doesNotContainKey("x");
        assertThat(r.toFields()).containsExactly(
                new DocField("holder_name", "Test User", null),
                new DocField("issue_date", "2025-03-31", null),
                new DocField("employer", "Acme", null),
                new DocField("net_pay", "50000", null));
    }

    @Test
    void unknownDocTypeBecomesOther() {
        assertThat(ExtractionResult.fromJson("{\"doc_type\":\"ration card\"}").docType()).isEqualTo("other");
    }

    @Test
    void otherFieldsDoNotOverrideCoreFields() {
        ExtractionResult r = ExtractionResult.fromJson(
                "{\"doc_type\":\"pan\",\"doc_number\":\"A\",\"other_fields\":{\"doc_number\":\"B\"}}");
        assertThat(r.toFields()).containsExactly(new DocField("doc_number", "A", null));
    }

    @Test
    void rejectsBadReplies() {
        assertThatThrownBy(() -> ExtractionResult.fromJson("sorry, I can't")).isInstanceOf(ExtractionException.class);
        assertThatThrownBy(() -> ExtractionResult.fromJson("{\"title\":\"x\"}")).isInstanceOf(ExtractionException.class);
        assertThatThrownBy(() -> ExtractionResult.fromJson("{SECRET 1234}"))
                .isInstanceOf(ExtractionException.class)
                .message().doesNotContain("SECRET");
    }

    @Test
    void toStringHidesValues() {
        assertThat(ExtractionResult.fromJson("{\"doc_type\":\"pan\",\"doc_number\":\"ABCDE1234F\"}").toString())
                .doesNotContain("ABCDE1234F");
    }
}
