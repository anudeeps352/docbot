package dev.anudeep.docbot.store;

/**
 * One row of {@code documents}. {@code id}, {@code createdAt} and {@code updatedAt} are null
 * for a document that has not been stored yet.
 */
public record Document(
        Long id,
        String driveFileId,
        String fileName,
        String mimeType,
        String driveModified,
        String docType,
        String title,
        String summary,
        String fullText,
        String extractor,
        String confidence,
        String createdAt,
        String updatedAt) {

    /** A document about to be stored: no id or timestamps yet. */
    public static Document unsaved(String driveFileId, String fileName, String mimeType, String driveModified,
            String docType, String title, String summary, String fullText, String extractor, String confidence) {
        return new Document(null, driveFileId, fileName, mimeType, driveModified, docType, title, summary,
                fullText, extractor, confidence, null, null);
    }

    /** Leaves out title, summary and text so a stray log line cannot leak document contents. */
    @Override
    public String toString() {
        return "Document[id=" + id + ", driveFileId=" + driveFileId + ", docType=" + docType
                + ", extractor=" + extractor + ", confidence=" + confidence + "]";
    }
}
