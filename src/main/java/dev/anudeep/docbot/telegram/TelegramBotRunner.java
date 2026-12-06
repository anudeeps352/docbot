package dev.anudeep.docbot.telegram;

import dev.anudeep.docbot.config.DocbotProperties;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;

/**
 * Starts long polling after startup (no webhook, no open ports: ADR 0004). Skipped for the
 * {@code ingest} and {@code ask} commands and when the token or owner id is not configured.
 */
@Component
public class TelegramBotRunner implements ApplicationRunner, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotRunner.class);

    private final DocbotProperties.Telegram config;
    private final OwnerChat chat;
    private final TelegramBot bot;
    private TelegramBotsLongPollingApplication app;

    public TelegramBotRunner(DocbotProperties props, OwnerChat chat, TelegramBot bot) {
        this.config = props.telegram();
        this.chat = chat;
        this.bot = bot;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // One-shot commands run and exit; they must not start polling.
        List<String> cmd = args.getNonOptionArgs();
        if (!cmd.isEmpty() && (cmd.get(0).equals("ingest") || cmd.get(0).equals("ask"))) {
            return;
        }
        if (!chat.isConfigured()) {
            log.warn("Telegram bot not started: set TELEGRAM_BOT_TOKEN and TELEGRAM_OWNER_ID");
            return;
        }
        app = new TelegramBotsLongPollingApplication();
        app.registerBot(config.botToken(), bot);
        log.info("Telegram bot started (long polling)");
    }

    @Override
    public void destroy() throws Exception {
        if (app != null) {
            app.close();
        }
    }
}
