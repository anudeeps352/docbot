package dev.anudeep.docbot.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** SQLite access for documents, their fields and agent runs. */
@Repository
public class DocumentStore {

    private final JdbcClient jdbc;

    public DocumentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Inserts the document, or updates the row with the same {@code driveFileId}, and replaces
     * all its fields. Returns the row id.
     */
    @Transactional
    public long upsert(Document doc, List<DocField> fields) {
        long id = jdbc.sql("""
                INSERT INTO documents (drive_file_id, file_name, mime_type, drive_modified, doc_type,
                                       title, summary, full_text, extractor, confidence, updated_at)
                VALUES (:driveFileId, :fileName, :mimeType, :driveModified, :docType,
                        :title, :summary, :fullText, :extractor, :confidence, CURRENT_TIMESTAMP)
                ON CONFLICT (drive_file_id) DO UPDATE SET
                    file_name = excluded.file_name, mime_type = excluded.mime_type,
                    drive_modified = excluded.drive_modified, doc_type = excluded.doc_type,
                    title = excluded.title, summary = excluded.summary, full_text = excluded.full_text,
                    extractor = excluded.extractor, confidence = excluded.confidence,
                    updated_at = CURRENT_TIMESTAMP
                RETURNING id
                """)
                .paramSource(doc)
                .query(Long.class)
                .single();

        jdbc.sql("DELETE FROM doc_fields WHERE doc_id = ?").param(id).update();
        for (DocField f : fields) {
            jdbc.sql("INSERT INTO doc_fields (doc_id, name, value, valid) VALUES (?, ?, ?, ?)")
                    .params(id, f.name(), f.value(), f.valid() == null ? null : (f.valid() ? 1 : 0))
                    .update();
        }
        return id;
    }

    public Optional<Document> findById(long id) {
        return jdbc.sql("SELECT * FROM documents WHERE id = ?").param(id).query(Document.class).optional();
    }

    public Optional<Document> findByDriveFileId(String driveFileId) {
        return jdbc.sql("SELECT * FROM documents WHERE drive_file_id = ?")
                .param(driveFileId).query(Document.class).optional();
    }

    public List<DocField> fieldsOf(long docId) {
        return jdbc.sql("SELECT name, value, valid FROM doc_fields WHERE doc_id = ? ORDER BY name")
                .param(docId)
                .query(DocumentStore::toField)
                .list();
    }

    public void delete(long id) {
        jdbc.sql("DELETE FROM documents WHERE id = ?").param(id).update();
    }

    /**
     * Plain keyword search, good enough for a few hundred personal documents. Each query word
     * scores 2 if it appears in the doc type, title or file name, else 1 if it appears in the
     * summary, field values or full text. Documents with no matching word are dropped, unless the
     * query is blank and {@code docType} is given (then every document of that type is returned).
     *
     * @param docType optional exact doc type filter, e.g. {@code pan}
     */
    public List<SearchHit> search(String query, String docType, int limit) {
        List<String> terms = terms(query);
        List<Row> rows = jdbc.sql("""
                SELECT d.id, d.doc_type, d.title, d.file_name, d.summary, d.full_text,
                       group_concat(f.value, ' ') AS field_values
                FROM documents d LEFT JOIN doc_fields f ON f.doc_id = d.id
                WHERE :docType IS NULL OR d.doc_type = :docType
                GROUP BY d.id
                """)
                .param("docType", blankToNull(docType))
                .query(Row.class)
                .list();

        if (terms.isEmpty()) {
            return docType == null || docType.isBlank()
                    ? List.of()
                    : rows.stream().limit(limit).map(Row::toHit).toList();
        }
        return rows.stream()
                .map(r -> new Scored(r, score(r, terms)))
                .filter(s -> s.score > 0)
                .sorted(Comparator.comparingInt(Scored::score).reversed()
                        .thenComparingLong(s -> s.row.id()))
                .limit(limit)
                .map(s -> s.row.toHit())
                .toList();
    }

    public long saveAgentRun(AgentRun run) {
        return jdbc.sql("""
                INSERT INTO agent_runs (question, steps_json, answer, model, tokens_in, tokens_out)
                VALUES (:question, :stepsJson, :answer, :model, :tokensIn, :tokensOut)
                RETURNING id
                """)
                .paramSource(run)
                .query(Long.class)
                .single();
    }

    // --- helpers ---

    private record Row(long id, String docType, String title, String fileName, String summary,
            String fullText, String fieldValues) {
        SearchHit toHit() {
            return new SearchHit(id, title, docType, summary);
        }
    }

    private record Scored(Row row, int score) {}

    private static int score(Row r, List<String> terms) {
        String strong = lower(r.docType()) + " " + lower(r.title()) + " " + lower(r.fileName());
        String weak = lower(r.summary()) + " " + lower(r.fieldValues()) + " " + lower(r.fullText());
        int score = 0;
        for (String t : terms) {
            if (strong.contains(t)) {
                score += 2;
            } else if (weak.contains(t)) {
                score += 1;
            }
        }
        return score;
    }

    private static List<String> terms(String query) {
        if (query == null) {
            return List.of();
        }
        return Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(t -> t.length() >= 2)
                .distinct()
                .toList();
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static DocField toField(ResultSet rs, int rowNum) throws SQLException {
        Object valid = rs.getObject("valid");
        return new DocField(rs.getString("name"), rs.getString("value"),
                valid == null ? null : ((Number) valid).intValue() == 1);
    }
}
