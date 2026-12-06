package dev.anudeep.docbot.tools;

import dev.anudeep.docbot.ingest.ExtractionResult;
import dev.anudeep.docbot.store.DocumentStore;
import dev.anudeep.docbot.store.SearchHit;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

/** {@code search_docs}: keyword search over the index. Returns up to 5 {id, title, doc_type, summary}. */
@Component
public class SearchDocsTool implements Tool {

    static final int LIMIT = 5;

    private final DocumentStore store;

    public SearchDocsTool(DocumentStore store) {
        this.store = store;
    }

    @Override
    public String name() {
        return "search_docs";
    }

    @Override
    public String description() {
        return "Search the owner's indexed documents by keywords (e.g. \"PAN card\", \"10th marksheet\", "
                + "\"March payslip\"). Returns up to 5 matches with id, title, doc_type and summary. "
                + "An empty list means no such document is indexed.";
    }

    @Override
    public String parametersSchema() {
        String types = String.join("\", \"", new TreeSet<>(ExtractionResult.DOC_TYPES));
        return """
                {"type": "object",
                 "properties": {
                   "query": {"type": "string", "description": "Keywords describing the document"},
                   "doc_type": {"type": "string", "enum": ["%s"], "description": "Optional: only this type"}
                 },
                 "required": ["query"]}
                """.formatted(types);
    }

    @Override
    public String execute(String argumentsJson) {
        Optional<JsonNode> parsed = ToolJson.parseArgs(argumentsJson);
        if (parsed.isEmpty()) {
            return ToolJson.error("arguments must be a JSON object");
        }
        JsonNode args = parsed.get();
        JsonNode query = args.path("query");
        if (!query.isString()) {
            return ToolJson.error("'query' (string) is required");
        }
        String docType = null;
        JsonNode type = args.path("doc_type");
        if (type.isString() && !type.asString().isBlank()) {
            docType = type.asString().trim().toLowerCase(Locale.ROOT);
            if (!ExtractionResult.DOC_TYPES.contains(docType)) {
                return ToolJson.error("unknown doc_type '" + docType + "', use one of " + new TreeSet<>(ExtractionResult.DOC_TYPES));
            }
        }

        ArrayNode results = ToolJson.JSON.createArrayNode();
        for (SearchHit hit : store.search(query.asString(), docType, LIMIT)) {
            var node = results.addObject().put("id", hit.id());
            ToolJson.putIfPresent(node, "title", Masking.maskText(hit.title()));
            ToolJson.putIfPresent(node, "doc_type", hit.docType());
            ToolJson.putIfPresent(node, "summary", Masking.maskText(hit.summary()));
        }
        return results.toString();
    }
}
