package dev.anudeep.docbot.ingest;

/**
 * Extraction failed. Messages are written to be safe to log: they never contain document text.
 * (Don't pass parser messages through, they can quote the input.)
 */
public class ExtractionException extends RuntimeException {

    public ExtractionException(String message) {
        super(message);
    }
}
