package dev.anudeep.docbot.store;

/**
 * One extracted field of a document, e.g. {@code doc_number} or {@code expiry_date}.
 *
 * @param valid true/false once validated, null if no validator ran
 */
public record DocField(String name, String value, Boolean valid) {

    /** Leaves out the value: it may be a full ID number. */
    @Override
    public String toString() {
        return "DocField[name=" + name + ", valid=" + valid + "]";
    }
}
