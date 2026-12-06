package dev.anudeep.docbot.llm;

/**
 * The model asking us to run a tool.
 *
 * @param id            set by the model; echo it back in {@link Message#toolResult}
 * @param name          tool name, e.g. {@code search_docs}
 * @param argumentsJson arguments as a JSON object string. The model can produce invalid JSON, so parse defensively.
 */
public record ToolCall(String id, String name, String argumentsJson) {}
