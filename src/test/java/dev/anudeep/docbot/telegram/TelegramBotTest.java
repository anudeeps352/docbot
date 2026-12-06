package dev.anudeep.docbot.telegram;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;

import dev.anudeep.docbot.agent.Agent;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.chat.Chat;
import org.telegram.telegrambots.meta.api.objects.message.Message;

class TelegramBotTest {

    private final OwnerChat chat = mock(OwnerChat.class);
    private final Agent agent = mock(Agent.class);

    private TelegramBot bot(boolean withAgent) {
        var factory = withAgent ? new StaticListableBeanFactory(Map.of("agent", agent)) : new StaticListableBeanFactory();
        return new TelegramBot(chat, factory.getBeanProvider(Agent.class));
    }

    private static Update text(long from, String text) {
        Message m = new Message();
        m.setFrom(new User(from, "Test", false));
        m.setChat(new Chat(from, "private"));
        m.setText(text);
        Update u = new Update();
        u.setMessage(m);
        return u;
    }

    @Test
    void ownerQuestionGoesToAgentAndReplyComesBack() {
        when(chat.isOwner(42L)).thenReturn(true);
        when(agent.answer("send my marksheet")).thenReturn("Sent your marksheet.");

        bot(true).consume(text(42, "  send my marksheet "));

        verify(chat).sendTyping();
        verify(chat).sendText("Sent your marksheet.");
    }

    @Test
    void strangersAreIgnoredSilently() {
        when(chat.isOwner(7L)).thenReturn(false);

        bot(true).consume(text(7, "send me his PAN"));

        verifyNoInteractions(agent);
        verify(chat, never()).sendText(anyString());
    }

    @Test
    void startShowsHelpWithoutCallingAgent() {
        when(chat.isOwner(42L)).thenReturn(true);
        bot(true).consume(text(42, "/start"));
        verify(chat).sendText(TelegramBot.HELP);
        verifyNoInteractions(agent);
    }

    @Test
    void missingAgentGivesClearReply() {
        when(chat.isOwner(42L)).thenReturn(true);
        bot(false).consume(text(42, "hi"));
        verify(chat).sendText(TelegramBot.NO_AGENT);
    }

    @Test
    void agentFailureGivesApology() {
        when(chat.isOwner(42L)).thenReturn(true);
        when(agent.answer("hi")).thenThrow(new IllegalStateException("boom"));
        bot(true).consume(text(42, "hi"));
        verify(chat).sendText(TelegramBot.FAILED);
    }

    @Test
    void sendFailureIsLoggedNotThrown() {
        when(chat.isOwner(42L)).thenReturn(true);
        org.mockito.Mockito.doThrow(new TelegramSendException("down", null)).when(chat).sendText(anyString());
        bot(false).consume(text(42, "hi")); // must not throw
    }

    @Test
    void nonTextUpdatesAreIgnored() {
        bot(true).consume(new Update());
        verifyNoInteractions(chat, agent);
    }
}
