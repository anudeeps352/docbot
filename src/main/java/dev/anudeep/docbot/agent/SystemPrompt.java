package dev.anudeep.docbot.agent;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/** Loads {@code prompts/system.txt} and fills in {@code {today}} (needed for "is anything expiring?"). */
public final class SystemPrompt {

    private static final String TEMPLATE = load();

    private SystemPrompt() {}

    public static String forDate(LocalDate today) {
        return TEMPLATE.replace("{today}", today.toString());
    }

    private static String load() {
        try (InputStream in = SystemPrompt.class.getResourceAsStream("/prompts/system.txt")) {
            if (in == null) {
                throw new IllegalStateException("prompts/system.txt missing from classpath");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
