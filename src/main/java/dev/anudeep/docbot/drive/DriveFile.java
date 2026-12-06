package dev.anudeep.docbot.drive;

/**
 * File metadata from the Drive folder.
 *
 * @param modifiedTime RFC 3339 timestamp; unchanged value means the file need not be re-processed
 * @param size         bytes, null for Google-native files (Docs, Sheets)
 */
public record DriveFile(String id, String name, String mimeType, String modifiedTime, Long size) {

    /** Leaves out the name: file names can contain ID numbers. */
    @Override
    public String toString() {
        return "DriveFile[id=" + id + ", mimeType=" + mimeType + "]";
    }
}
