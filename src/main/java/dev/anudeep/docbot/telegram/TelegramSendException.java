package dev.anudeep.docbot.telegram;

/** Sending to Telegram failed. */
public class TelegramSendException extends RuntimeException {

    public TelegramSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
