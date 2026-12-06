package dev.anudeep.docbot.telegram;

import dev.anudeep.docbot.config.DocbotProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.meta.generics.TelegramClient;

@Configuration
public class TelegramConfig {

    /** Always created; with no token, calls fail and {@link OwnerChat#isConfigured()} is false. */
    @Bean
    TelegramClient telegramClient(DocbotProperties props) {
        String token = props.telegram().botToken();
        return new OkHttpTelegramClient(token == null ? "" : token);
    }
}
