package dev.anudeep.docbot.llm;

import java.util.List;

/**
 * The model's reply to one {@link LlmClient#chat} call.
 *
 * @param content      text answer; may be null when the model only calls tools
 * @param toolCalls    tools the model wants run, empty if it is done
 * @param finishReason provider's reason, e.g. {@code stop}, {@code tool_calls}, {@code length}
 */
public record LlmResponse(String content, List<ToolCall> toolCalls, String finishReason, Usage usage) {

    public LlmResponse {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        usage = usage == null ? Usage.NONE : usage;
    }

    public boolean hasToolCalls() {
        return !toolCalls.isEmpty();
    }

    /** The assistant message to append to the history before sending tool results back. */
    public Message toMessage() {
        return Message.assistant(content, toolCalls);
    }
}
