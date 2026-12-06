package dev.anudeep.docbot.ingest;

import dev.anudeep.docbot.drive.DriveClient;
import dev.anudeep.docbot.drive.DriveFile;
import dev.anudeep.docbot.llm.LlmException;
import dev.anudeep.docbot.store.Document;
import dev.anudeep.docbot.store.DocumentStore;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The ingestion workflow: code decides every step, the LLM only reads the image (ADR 0001).
 *
 * <p>For each file in the Drive folder:
 * <ol>
 *   <li>unchanged since last run ({@code modifiedTime}) -> skip</li>
 *   <li>type we can't send to the vision model (HEIC, Google Docs, ...) -> skip</li>
 *   <li>name says it's a local-only type -> store a stub, never download or send it</li>
 *   <li>otherwise download -> vision extraction -> store document and fields</li>
 * </ol>
 * One file failing does not stop the run. Logs carry Drive file ids, never names or contents.
 */
@Component
public class Ingester {

    public enum Outcome { INGESTED, LOCAL_ONLY, UNCHANGED, UNSUPPORTED, FAILED }

    private static final Logger log = LoggerFactory.getLogger(Ingester.class);

    private final DriveClient drive;
    private final VisionExtractor extractor;
    private final DocumentStore store;
    private final LocalOnlyNameRule localOnly;

    public Ingester(DriveClient drive, VisionExtractor extractor, DocumentStore store, LocalOnlyNameRule localOnly) {
        this.drive = drive;
        this.extractor = extractor;
        this.store = store;
        this.localOnly = localOnly;
    }

    public IngestReport ingestAll() {
        List<Outcome> outcomes = new ArrayList<>();
        for (DriveFile file : drive.listFolder()) {
            Outcome outcome = ingest(file);
            log.info("Ingest {} -> {}", file.id(), outcome);
            outcomes.add(outcome);
        }
        IngestReport report = IngestReport.of(outcomes);
        log.info("Ingest finished: {}", report.counts());
        return report;
    }

    Outcome ingest(DriveFile file) {
        Optional<Document> existing = store.findByDriveFileId(file.id());
        if (existing.isPresent() && Objects.equals(existing.get().driveModified(), file.modifiedTime())) {
            return Outcome.UNCHANGED;
        }
        if (!VisionExtractor.supports(file.mimeType())) {
            log.info("Skipping {}: type {} is not supported yet", file.id(), file.mimeType());
            return Outcome.UNSUPPORTED;
        }

        Optional<String> sensitiveType = localOnly.match(file.name());
        if (sensitiveType.isPresent()) {
            String type = sensitiveType.get();
            store.upsert(Document.unsaved(file.id(), file.name(), file.mimeType(), file.modifiedTime(), type,
                    LocalOnlyNameRule.label(type),
                    LocalOnlyNameRule.label(type) + ". Fields not extracted: local-only type, kept off cloud models.",
                    null, "filename", "needs_review"), List.of());
            return Outcome.LOCAL_ONLY;
        }

        try {
            byte[] content = drive.download(file.id());
            ExtractionResult result = extractor.extract(content, file.mimeType());
            if (localOnly.isLocalOnly(result.docType())) {
                log.warn("File {} turned out to be a local-only type ({}) and was sent to the cloud model. "
                        + "Rename it so its name says what it is.", file.id(), result.docType());
            }
            store.upsert(Document.unsaved(file.id(), file.name(), file.mimeType(), file.modifiedTime(),
                    result.docType(), result.title(), result.summary(), null, extractor.name(), null),
                    result.toFields());
            return Outcome.INGESTED;
        } catch (ExtractionException | LlmException | UncheckedIOException e) {
            // Our own exception messages are safe to log; no stack trace (causes may quote content).
            log.warn("Ingest of {} failed: {}: {}", file.id(), e.getClass().getSimpleName(), e.getMessage());
            return Outcome.FAILED;
        }
    }
}
