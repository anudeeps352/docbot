package dev.anudeep.docbot.agent;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import dev.anudeep.docbot.llm.LlmClient;
import dev.anudeep.docbot.llm.LlmResponse;
import dev.anudeep.docbot.llm.Message;
import dev.anudeep.docbot.llm.ToolCall;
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

    private final LlmClient llm;
    private final ToolRegistry tools;
    private final DocumentStore store;

    public AgentLoop(LlmClient llm, ToolRegistry tools,
            DocumentStore store) {
        this.llm = llm;
        this.tools = tools;
        this.store = store;
    }

    @Override
    public String answer(String question) {
        List<Message> messages = new ArrayList<>();
        messages.add(Message.system(SystemPrompt.forDate(LocalDate.now())));
        messages.add(Message.user(question));

        // The loop: at most MAX_STEPS calls to the model. step goes 1, 2, 3, 4, 5, 6.
        for (int step = 1; step <= MAX_STEPS; step++) {

            // Call the model with the whole conversation so far, plus the tool definitions.
            LlmResponse response = llm.chat(messages, tools.specs());

            // No tool calls: the model answered in text. This is the normal way out of the
            // loop.
            if (!response.hasToolCalls()) {
                return response.content();
            }

            // The model asked for tools: first add its request to the conversation.
            messages.add(response.toMessage());

            for (ToolCall call : response.toolCalls()) {
                System.out.println("Step " + step + ": model wants " + call.name() + " " + call.argumentsJson());

                // Find the tool by name, run it with the model's arguments,
                // and add the result to the conversation, tied to call.id().
                Tool tool = tools.find(call.name()).get();
                String toolResult = tool.execute(call.argumentsJson());
                messages.add(Message.toolResult(call.id(), toolResult));
            }

            // Nothing else to do here: the for loop goes round and calls the model again,
            // now with the tool results in the conversation.
        }

        // Only reached if the model never gave a final answer within MAX_STEPS calls.
        return "Sorry, I couldn't finish that. Please try asking in a different way.";
    }
}
