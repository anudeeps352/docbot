package dev.anudeep.docbot.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import dev.anudeep.docbot.config.DocbotProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.generics.TelegramClient;

class OwnerChatTest {

    private final TelegramClient client = mock(TelegramClient.class);

    static DocbotProperties props(String token, Long owner) {
        return new DocbotProperties(new DocbotProperties.Telegram(token, owner), null, null, null, null, null);
    }

    @Test
    void configuredOnlyWithTokenAndOwner() {
        assertThat(new OwnerChat(client, props("t", 42L)).isConfigured()).isTrue();
        assertThat(new OwnerChat(client, props("", 42L)).isConfigured()).isFalse();
        assertThat(new OwnerChat(client, props("t", 0L)).isConfigured()).isFalse();
        assertThat(new OwnerChat(client, props("t", 42L)).isOwner(42L)).isTrue();
        assertThat(new OwnerChat(client, props("t", 42L)).isOwner(7L)).isFalse();
        assertThat(new OwnerChat(client, props("t", 0L)).isOwner(0L)).isFalse();
    }

    @Test
    void longTextIsSplitAtTelegramLimit() throws Exception {
        new OwnerChat(client, props("t", 42L)).sendText("a".repeat(OwnerChat.MAX_TEXT + 10));

        ArgumentCaptor<SendMessage> sent = ArgumentCaptor.forClass(SendMessage.class);
        verify(client, times(2)).execute(sent.capture());
        List<SendMessage> msgs = sent.getAllValues();
        assertThat(msgs.get(0).getChatId()).isEqualTo("42");
        assertThat(msgs.get(0).getText()).hasSize(OwnerChat.MAX_TEXT);
        assertThat(msgs.get(1).getText()).hasSize(10);
    }

    @Test
    void sendsDocumentToOwner() throws Exception {
        new OwnerChat(client, props("t", 42L)).sendDocument(new byte[] {1, 2}, "slip.pdf");

        ArgumentCaptor<SendDocument> sent = ArgumentCaptor.forClass(SendDocument.class);
        verify(client).execute(sent.capture());
        assertThat(sent.getValue().getChatId()).isEqualTo("42");
        assertThat(sent.getValue().getDocument().getMediaName()).isEqualTo("slip.pdf");
    }
}
