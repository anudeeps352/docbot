package dev.anudeep.docbot.llm;

import java.util.List;

/**
 * One message in the conversation. Use the factory methods, they encode which fields each role uses:
 * <ul>
 *   <li>SYSTEM / USER: {@code content}</li>
 *   <li>ASSISTANT: {@code content} and/or {@code toolCalls}</li>
 *   <li>TOOL: {@code content} (the tool's JSON result) and {@code toolCallId}</li>
 * </ul>
 */
public record Message(Role role, String content, List<ToolCall> toolCalls, String toolCallId) {

    public Message {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public static Message system(String content) {
        return new Message(Role.SYSTEM, content, List.of(), null);
    }

    public static Message user(String content) {
        return new Message(Role.USER, content, List.of(), null);
    }

    public static Message assistant(String content, List<ToolCall> toolCalls) {
        return new Message(Role.ASSISTANT, content, toolCalls, null);
    }

    public static Message toolResult(String toolCallId, String resultJson) {
        return new Message(Role.TOOL, resultJson, List.of(), toolCallId);
    }
}
