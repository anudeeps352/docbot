package dev.anudeep.docbot.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "docbot")
public record DocbotProperties(
        Telegram telegram,
        Llm llm,
        Drive drive,
        Db db,
        Ocr ocr,
        Privacy privacy) {

    public record Telegram(String botToken, Long ownerId) {}

    public record Llm(String provider, String baseUrl, String model, String apiKey) {}

    public record Drive(String folderId, String credentialsPath, String tokensDir) {}

    public record Db(String path) {}

    public record Ocr(String ollamaBaseUrl, String model) {}

    public record Privacy(List<String> localOnlyTypes) {}
}
