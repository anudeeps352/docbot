package dev.anudeep.docbot.agent;

/**
 * Answers one question from the owner. The Telegram handler (and later the evals) call this;
 * {@code AgentLoop} implements it. Files are not returned here: {@code send_doc} sends them to the
 * owner's chat directly.
 */
public interface Agent {

    String answer(String question);
}
