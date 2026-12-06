package dev.anudeep.docbot.ingest;

import dev.anudeep.docbot.store.DocField;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** The extraction contract from {@code docs/technical.md}, the same for every extractor. */
public record ExtractionResult(
        String docType,
        String title,
        String holderName,
        String docNumber,
        String issueDate,
        String expiryDate,
        String summary,
        Map<String, String> otherFields) {

    public static final Set<String> DOC_TYPES =
            Set.of("pan", "aadhaar", "passport", "voter_id", "bank", "marksheet", "payslip", "bill", "certificate", "other");

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    public ExtractionResult {
        otherFields = otherFields == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(otherFields));
    }

    /**
     * Parses a model reply. Tolerates code fences and text around the object; an unknown
     * {@code doc_type} becomes {@code other}.
     *
     * @throws ExtractionException if there is no JSON object or no {@code doc_type}
     */
    public static ExtractionResult fromJson(String text) {
        if (text == null) {
            throw new ExtractionException("Empty extraction reply");
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new ExtractionException("Extraction reply contains no JSON object");
        }
        JsonNode root;
        try {
            root = JSON.readTree(text.substring(start, end + 1));
        } catch (JacksonException e) {
            throw new ExtractionException("Extraction reply is not valid JSON");
        }
        String docType = str(root, "doc_type");
        if (docType == null) {
            throw new ExtractionException("Extraction reply has no doc_type");
        }
        docType = docType.trim().toLowerCase(Locale.ROOT);
        if (!DOC_TYPES.contains(docType)) {
            docType = "other";
        }
        Map<String, String> other = new LinkedHashMap<>();
        JsonNode otherNode = root.path("other_fields");
        if (otherNode.isObject()) {
            for (Map.Entry<String, JsonNode> e : otherNode.properties()) {
                JsonNode v = e.getValue();
                if (!v.isNull()) {
                    other.put(e.getKey(), v.isValueNode() ? v.asString() : v.toString());
                }
            }
        }
        return new ExtractionResult(docType, str(root, "title"), str(root, "holder_name"), str(root, "doc_number"),
                str(root, "issue_date"), str(root, "expiry_date"), str(root, "summary"), other);
    }

    /** Rows for {@code doc_fields}. Not validated yet (Stage 2), so {@code valid} is null. */
    public List<DocField> toFields() {
        Map<String, String> all = new LinkedHashMap<>();
        all.put("holder_name", holderName);
        all.put("doc_number", docNumber);
        all.put("issue_date", issueDate);
        all.put("expiry_date", expiryDate);
        otherFields.forEach(all::putIfAbsent);
        List<DocField> fields = new ArrayList<>();
        all.forEach((name, value) -> {
            if (value != null && !value.isBlank()) {
                fields.add(new DocField(name, value, null));
            }
        });
        return fields;
    }

    /** Leaves out every extracted value. */
    @Override
    public String toString() {
        return "ExtractionResult[docType=" + docType + ", fields=" + toFields().size() + "]";
    }

    private static String str(JsonNode root, String name) {
        JsonNode n = root.path(name);
        if (n.isMissingNode() || n.isNull()) {
            return null;
        }
        String s = n.asString().trim();
        return s.isEmpty() || s.equalsIgnoreCase("null") ? null : s;
    }
}
