package dev.anudeep.docbot.tools;

import dev.anudeep.docbot.store.DocField;
import dev.anudeep.docbot.store.Document;
import dev.anudeep.docbot.store.DocumentStore;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@code get_doc_details}: the extracted fields of one document.
 * Returns {id, title, doc_type, fields{name: {value, valid}}, confidence}. ID numbers are masked.
 */
@Component
public class GetDocDetailsTool implements Tool {

    private final DocumentStore store;

    public GetDocDetailsTool(DocumentStore store) {
        this.store = store;
    }

    @Override
    public String name() {
        return "get_doc_details";
    }

    @Override
    public String description() {
        return "Get the extracted fields of one document (holder name, dates, amounts, ...) by its id from "
                + "search_docs. ID numbers are masked to their last 4 characters. 'valid' is true/false once "
                + "a field was checked, absent if not checked. confidence 'needs_review' means the fields "
                + "were not extracted or need the owner's confirmation.";
    }

    @Override
    public String parametersSchema() {
        return """
                {"type": "object",
                 "properties": {"doc_id": {"type": "integer", "description": "Document id from search_docs"}},
                 "required": ["doc_id"]}
                """;
    }

    @Override
    public String execute(String argumentsJson) {
        Optional<JsonNode> parsed = ToolJson.parseArgs(argumentsJson);
        if (parsed.isEmpty()) {
            return ToolJson.error("arguments must be a JSON object");
        }
        JsonNode id = parsed.get().path("doc_id");
        // Models sometimes send numbers as strings ("3"); accept both.
        if (!(id.isIntegralNumber() || (id.isString() && id.asString().matches("\\d+")))) {
            return ToolJson.error("'doc_id' (integer) is required");
        }
        long docId = id.asLong();
        Optional<Document> doc = store.findById(docId);
        if (doc.isEmpty()) {
            return ToolJson.error("no document with id " + docId);
        }
        Document d = doc.get();

        ObjectNode out = ToolJson.JSON.createObjectNode().put("id", d.id());
        ToolJson.putIfPresent(out, "title", Masking.maskText(d.title()));
        ToolJson.putIfPresent(out, "doc_type", d.docType());
        ObjectNode fields = out.putObject("fields");
        for (DocField f : store.fieldsOf(docId)) {
            String value = "doc_number".equals(f.name()) ? Masking.maskId(f.value()) : Masking.maskText(f.value());
            ObjectNode field = fields.putObject(f.name()).put("value", value);
            if (f.valid() != null) {
                field.put("valid", f.valid());
            }
        }
        ToolJson.putIfPresent(out, "confidence", d.confidence());
        return out.toString();
    }
}
