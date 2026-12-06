package dev.anudeep.docbot.llm;

/** A failed LLM call: network error, non-2xx status or an unreadable response. */
public class LlmException extends RuntimeException {

    public LlmException(String message) {
        super(message);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}
