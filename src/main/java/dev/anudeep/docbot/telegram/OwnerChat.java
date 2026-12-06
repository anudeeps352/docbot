package dev.anudeep.docbot.telegram;

import dev.anudeep.docbot.config.DocbotProperties;
import java.io.ByteArrayInputStream;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.methods.ActionType;
import org.telegram.telegrambots.meta.api.methods.send.SendChatAction;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

/**
 * The owner's private chat with the bot, the only chat DocBot ever writes to. (In a private chat,
 * the chat id equals the user id.)
 */
@Component
public class OwnerChat {

    /** Telegram's limit per text message. */
    static final int MAX_TEXT = 4096;

    private final TelegramClient client;
    private final String token;
    private final Long ownerId;

    public OwnerChat(TelegramClient client, DocbotProperties props) {
        this.client = client;
        this.token = props.telegram().botToken();
        this.ownerId = props.telegram().ownerId();
    }

    public boolean isConfigured() {
        return token != null && !token.isBlank() && ownerId != null && ownerId != 0;
    }

    public boolean isOwner(Long userId) {
        return isConfigured() && ownerId.equals(userId);
    }

    public void sendText(String text) {
        String t = text == null || text.isBlank() ? "(empty reply)" : text;
        for (int i = 0; i < t.length(); i += MAX_TEXT) {
            send(SendMessage.builder().chatId(ownerId).text(t.substring(i, Math.min(t.length(), i + MAX_TEXT))).build());
        }
    }

    public void sendDocument(byte[] content, String fileName) {
        try {
            client.execute(SendDocument.builder()
                    .chatId(ownerId)
                    .document(new InputFile(new ByteArrayInputStream(content), fileName))
                    .build());
        } catch (TelegramApiException e) {
            throw new TelegramSendException("Sending a document to Telegram failed", e);
        }
    }

    /** Shows "typing..." while the agent works. Best effort. */
    public void sendTyping() {
        try {
            client.execute(SendChatAction.builder().chatId(ownerId).action(ActionType.TYPING.toString()).build());
        } catch (TelegramApiException | RuntimeException ignored) {
            // cosmetic only
        }
    }

    private void send(SendMessage message) {
        try {
            client.execute(message);
        } catch (TelegramApiException e) {
            throw new TelegramSendException("Sending a message to Telegram failed", e);
        }
    }
}
