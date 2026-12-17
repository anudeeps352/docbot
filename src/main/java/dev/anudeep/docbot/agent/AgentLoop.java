package dev.anudeep.docbot.agent;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import dev.anudeep.docbot.llm.LlmClient;
import dev.anudeep.docbot.llm.LlmResponse;
import dev.anudeep.docbot.llm.Message;
import dev.anudeep.docbot.llm.ToolCall;
import dev.anudeep.docbot.llm.Usage;
import dev.anudeep.docbot.store.AgentRun;
import dev.anudeep.docbot.store.DocumentStore;
import dev.anudeep.docbot.tools.Tool;
import dev.anudeep.docbot.tools.ToolRegistry;

@Component
public class AgentLoop implements Agent {

    /**
     * Safety brake: never call the model more than this many times for one
     * question.
     */
    private static final int MAX_STEPS = 6;
    private static final Logger log = LoggerFactory.getLogger(AgentLoop.class);

    private final LlmClient llm;
    private final ToolRegistry tools;
    private final DocumentStore store;

    public AgentLoop(LlmClient llm, ToolRegistry tools,
            DocumentStore store) {
        this.llm = llm;
        this.tools = tools;
        this.store = store;
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String stepsToJson(List<String> steps) {
        if (steps.isEmpty()) return "[]";
        return "[\"" + String.join("\",\"", steps) + "\"]";
    }

    @Override
    public String answer(String question) {
        List<Message> messages = new ArrayList<>();
        messages.add(Message.system(SystemPrompt.forDate(LocalDate.now())));
        messages.add(Message.user(question));

        Usage totalUsage = Usage.NONE;
        List<String> steps = new ArrayList<>();
        // The loop: at most MAX_STEPS calls to the model. step goes 1, 2, 3, 4, 5, 6.
        for (int step = 1; step <= MAX_STEPS; step++) {

            // Call the model with the whole conversation so far, plus the tool definitions.
            LlmResponse response;
            try {
                response = llm.chat(messages, tools.specs());
            } catch (Exception e) {
                log.error("LLM call failed at step {}: {}", step, e.getMessage());
                String fallback = "Sorry, something went wrong reaching the model. Please try again.";
                store.saveAgentRun(new AgentRun(question, stepsToJson(steps), fallback, llm.model(),
                        totalUsage.inputTokens(), totalUsage.outputTokens()));
                return fallback;
            }
            totalUsage = totalUsage.plus(response.usage());

            // No tool calls: the model answered in text. This is the normal way out of the
            // loop.
            if (!response.hasToolCalls()) {
                String text = response.content();
                if (text != null && !text.isBlank()) {
                    store.saveAgentRun(new AgentRun(question, stepsToJson(steps), text, llm.model(), totalUsage.inputTokens(),
                            totalUsage.outputTokens()));
                    return text;
                }
                String fallback = "I wasn't able to come up with a response. Please try again.";
                store.saveAgentRun(new AgentRun(question, stepsToJson(steps), fallback, llm.model(), totalUsage.inputTokens(),
                        totalUsage.outputTokens()));
                return fallback;
            }

            // The model asked for tools: first add its request to the conversation.
            messages.add(response.toMessage());

            for (ToolCall call : response.toolCalls()) {
                log.info("Step {}: calling {} ({} chars)", step, call.name(), call.argumentsJson().length());
                steps.add(call.name());

                Optional<Tool> maybeTool = tools.find(call.name());
                if (maybeTool.isPresent()) {
                    try {
                        String toolResult = maybeTool.get().execute(call.argumentsJson());
                        messages.add(Message.toolResult(call.id(), toolResult));
                    } catch (Exception e) {
                        messages.add(Message.toolResult(call.id(),
                                "{\"error\":\"Tool failed: " + escapeJson(e.getMessage()) + "\"}"));
                        log.warn("Step {}: {} threw: {}", step, call.name(), e.getMessage());
                    }

                } else {
                    messages.add(Message.toolResult(call.id(),
                            "{\"error\":\"Unknown tool: " + escapeJson(call.name()) + "\"}"));
                    log.warn("Step {}: unknown tool {}", step, call.name());
                }
            }

            // Nothing else to do here: the for loop goes round and calls the model again,
            // now with the tool results in the conversation.
        }

        // Only reached if the model never gave a final answer within MAX_STEPS calls.
        log.warn("Max steps reached for question ({} chars)", question.length());
        String fallback = "Sorry, I couldn't finish that. Please try asking in a different way.";
        store.saveAgentRun(new AgentRun(question, stepsToJson(steps), fallback, llm.model(), totalUsage.inputTokens(),
                totalUsage.outputTokens()));
        return fallback;
    }
}
