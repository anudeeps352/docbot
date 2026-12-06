package dev.anudeep.docbot.store;

/**
 * One agent run, for {@code agent_runs}. {@code stepsJson} must not contain document text or
 * unmasked ID numbers.
 */
public record AgentRun(String question, String stepsJson, String answer, String model, int tokensIn, int tokensOut) {}
