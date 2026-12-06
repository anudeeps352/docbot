package dev.anudeep.docbot.telegram;

import dev.anudeep.docbot.agent.Agent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;

/**
 * Handles incoming Telegram updates. Only the owner's text messages are answered; everyone else
 * is ignored without a reply. Message text is never logged.
 */
@Component
public class TelegramBot implements LongPollingSingleThreadUpdateConsumer {

    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);

    static final String HELP = """
            Hi! I can find your documents and answer questions about them.
            Try: "send my 10th marksheet" or "when was my transfer certificate issued?\"""";
    static final String NO_AGENT = "I'm running, but the agent isn't written yet (AgentLoop).";
    static final String FAILED = "Sorry, something went wrong. Please try again.";

    private final OwnerChat chat;
    private final ObjectProvider<Agent> agent;

    public TelegramBot(OwnerChat chat, ObjectProvider<Agent> agent) {
        this.chat = chat;
        this.agent = agent;
    }

    @Override
    public void consume(Update update) {
        try {
            handle(update);
        } catch (RuntimeException e) {
            // The polling library would swallow this; log it (no message text) so failures are visible.
            log.warn("Handling a Telegram update failed: {}: {}", e.getClass().getSimpleName(), e.getMessage());
        }
    }

    private void handle(Update update) {
        if (!update.hasMessage() || !update.getMessage().hasText()) {
            return;
        }
        Message message = update.getMessage();
        Long from = message.getFrom() == null ? null : message.getFrom().getId();
        if (!chat.isOwner(from)) {
            log.info("Ignored a message from non-owner user {}", from);
            return;
        }

        String text = message.getText().strip();
        if (text.equals("/start") || text.equals("/help")) {
            log.info("Owner sent {}", text);
            chat.sendText(HELP);
            return;
        }

        log.info("Question from owner ({} chars)", text.length());
        Agent a = agent.getIfAvailable();
        if (a == null) {
            chat.sendText(NO_AGENT);
            return;
        }
        chat.sendTyping();
        String reply;
        try {
            reply = a.answer(text);
        } catch (RuntimeException e) {
            log.warn("Agent failed: {}", e.getClass().getSimpleName());
            reply = FAILED;
        }
        chat.sendText(reply);
        log.info("Replied to owner ({} chars)", reply.length());
    }
}
