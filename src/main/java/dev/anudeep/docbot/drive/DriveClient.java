package dev.anudeep.docbot.drive;

import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.extensions.java6.auth.oauth2.AuthorizationCodeInstalledApp;
import com.google.api.client.extensions.jetty.auth.oauth2.LocalServerReceiver;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow;
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.store.FileDataStoreFactory;
import com.google.api.services.drive.Drive;
import com.google.api.services.drive.DriveScopes;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.FileList;
import dev.anudeep.docbot.config.DocbotProperties;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Read-only access to the one Drive folder, as the owner (OAuth "installed app" flow).
 *
 * <p>The first call opens the OAuth flow: the consent URL is logged, and after consent Google
 * redirects to {@code http://localhost:8888/Callback}. The refresh token is stored in
 * {@code docbot.drive.tokens-dir} and reused afterwards. Nothing happens at startup, so the app
 * (and tests) start without credentials.
 */
@Component
public class DriveClient {

    private static final Logger log = LoggerFactory.getLogger(DriveClient.class);
    private static final JsonFactory JSON = GsonFactory.getDefaultInstance();
    private static final int OAUTH_CALLBACK_PORT = 8888;
    private static final String FOLDER_MIME = "application/vnd.google-apps.folder";

    private final DocbotProperties.Drive config;
    private volatile Drive drive;

    public DriveClient(DocbotProperties props) {
        this.config = props.drive();
    }

    /** All files directly in the configured folder (not trashed, no sub-folders). */
    public List<DriveFile> listFolder() {
        String folderId = config.folderId();
        if (folderId == null || folderId.isBlank()) {
            throw new IllegalStateException("docbot.drive.folder-id (GOOGLE_DRIVE_FOLDER_ID) is not set");
        }
        String q = "'" + folderId.replace("'", "\'") + "' in parents and trashed = false and mimeType != '" + FOLDER_MIME + "'";
        List<DriveFile> files = new ArrayList<>();
        String pageToken = null;
        try {
            do {
                FileList page = drive().files().list()
                        .setQ(q)
                        .setFields("nextPageToken, files(id, name, mimeType, modifiedTime, size)")
                        .setPageSize(100)
                        .setPageToken(pageToken)
                        .execute();
                for (File f : page.getFiles()) {
                    files.add(new DriveFile(f.getId(), f.getName(), f.getMimeType(),
                            f.getModifiedTime() == null ? null : f.getModifiedTime().toStringRfc3339(), f.getSize()));
                }
                pageToken = page.getNextPageToken();
            } while (pageToken != null);
        } catch (IOException e) {
            throw new UncheckedIOException("Listing Drive folder failed", e);
        }
        log.info("Drive folder listed: {} files", files.size());
        return files;
    }

    /** Downloads a file's bytes. Google-native files (Docs, Sheets) cannot be downloaded this way. */
    public byte[] download(String fileId) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            drive().files().get(fileId).executeMediaAndDownloadTo(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Downloading Drive file " + fileId + " failed", e);
        }
    }

    private Drive drive() {
        Drive d = drive;
        if (d == null) {
            synchronized (this) {
                if (drive == null) {
                    drive = connect();
                }
                d = drive;
            }
        }
        return d;
    }

    private Drive connect() {
        Path secretsPath = Path.of(config.credentialsPath());
        if (!Files.isReadable(secretsPath)) {
            throw new IllegalStateException("Google OAuth client file not found at " + secretsPath
                    + " (set GOOGLE_CREDENTIALS_PATH)");
        }
        try (Reader reader = Files.newBufferedReader(secretsPath, StandardCharsets.UTF_8)) {
            NetHttpTransport transport = GoogleNetHttpTransport.newTrustedTransport();
            GoogleClientSecrets secrets = GoogleClientSecrets.load(JSON, reader);
            GoogleAuthorizationCodeFlow flow = new GoogleAuthorizationCodeFlow.Builder(
                    transport, JSON, secrets, List.of(DriveScopes.DRIVE_READONLY))
                    .setDataStoreFactory(new FileDataStoreFactory(Path.of(config.tokensDir()).toFile()))
                    .setAccessType("offline")
                    .build();
            LocalServerReceiver receiver = new LocalServerReceiver.Builder().setPort(OAUTH_CALLBACK_PORT).build();
            // No browser on a server: log the consent URL instead of opening it.
            Credential credential = new AuthorizationCodeInstalledApp(flow, receiver,
                    url -> log.info("Authorize Drive access by opening this URL: {}", url))
                    .authorize("owner");
            return new Drive.Builder(transport, JSON, credential).setApplicationName("docbot").build();
        } catch (IOException e) {
            throw new UncheckedIOException("Google Drive authorization failed", e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not create HTTPS transport for Google APIs", e);
        }
    }
}
