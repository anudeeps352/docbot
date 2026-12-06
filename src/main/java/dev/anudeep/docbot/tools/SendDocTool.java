package dev.anudeep.docbot.tools;

import dev.anudeep.docbot.drive.DriveClient;
import dev.anudeep.docbot.store.Document;
import dev.anudeep.docbot.store.DocumentStore;
import dev.anudeep.docbot.telegram.OwnerChat;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * {@code send_doc}: downloads the original file from Drive and sends it to the owner's Telegram
 * chat. Returns {sent: true, file_name}. The file itself never passes through the model.
 */
@Component
public class SendDocTool implements Tool {

    private final DocumentStore store;
    private final DriveClient drive;
    private final OwnerChat chat;

    public SendDocTool(DocumentStore store, DriveClient drive, OwnerChat chat) {
        this.store = store;
        this.drive = drive;
        this.chat = chat;
    }

    @Override
    public String name() {
        return "send_doc";
    }

    @Override
    public String description() {
        return "Send the original file of one document (by id from search_docs) to the owner's Telegram chat. "
                + "Use it when the owner asks to send, share or show a document. Returns {sent, file_name}.";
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
        OptionalLong id = ToolJson.docId(parsed.get(), "doc_id");
        if (id.isEmpty()) {
            return ToolJson.error("'doc_id' (integer) is required");
        }
        Optional<Document> doc = store.findById(id.getAsLong());
        if (doc.isEmpty()) {
            return ToolJson.error("no document with id " + id.getAsLong());
        }
        if (!chat.isConfigured()) {
            return ToolJson.error("Telegram is not configured, cannot send files");
        }
        Document d = doc.get();
        chat.sendDocument(drive.download(d.driveFileId()), d.fileName());
        return ToolJson.JSON.createObjectNode()
                .put("sent", true)
                .put("file_name", Masking.maskText(d.fileName()))
                .toString();
    }
}
