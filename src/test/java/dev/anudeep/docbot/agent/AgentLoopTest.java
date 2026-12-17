package dev.anudeep.docbot.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import dev.anudeep.docbot.llm.LlmClient;
import dev.anudeep.docbot.llm.LlmResponse;
import dev.anudeep.docbot.llm.Message;
import dev.anudeep.docbot.llm.ToolCall;
import dev.anudeep.docbot.llm.ToolSpec;
import dev.anudeep.docbot.llm.Usage;
import dev.anudeep.docbot.store.AgentRun;
import dev.anudeep.docbot.store.DocumentStore;
import dev.anudeep.docbot.tools.Tool;
import dev.anudeep.docbot.tools.ToolRegistry;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AgentLoopTest {

    DocumentStore store;
    ArgumentCaptor<AgentRun> runCaptor;

    @BeforeEach
    void setup() {
        store = mock(DocumentStore.class);
        runCaptor = ArgumentCaptor.forClass(AgentRun.class);
    }

    private AgentLoop loop(LlmClient llm, Tool... tools) {
        return new AgentLoop(llm, new ToolRegistry(List.of(tools)), store);
    }

    private static LlmClient fakeLlm(BiFunction<List<Message>, List<ToolSpec>, LlmResponse> chat) {
        return new LlmClient() {
            @Override public LlmResponse chat(List<Message> messages, List<ToolSpec> tools) {
                return chat.apply(messages, tools);
            }
            @Override public String extract(byte[] image, String mimeType, String prompt) {
                throw new UnsupportedOperationException();
            }
            @Override public String model() { return "test-model"; }
        };
    }

    private static Tool fakeSearchTool() {
        return new Tool() {
            @Override public String name() { return "search_docs"; }
            @Override public String description() { return "search"; }
            @Override public String parametersSchema() { return "{\"type\":\"object\"}"; }
            @Override public String execute(String args) { return "[{\"id\":1,\"title\":\"PAN\"}]"; }
        };
    }

    private static Tool throwingTool() {
        return new Tool() {
            @Override public String name() { return "boom"; }
            @Override public String description() { return "explodes"; }
            @Override public String parametersSchema() { return "{\"type\":\"object\"}"; }
            @Override public String execute(String args) { throw new RuntimeException("Drive is down"); }
        };
    }

    // --- Tests ---

    @Test
    void directTextAnswer() {
        LlmClient llm = fakeLlm((msgs, tools) -> new LlmResponse("Hello!", List.of(), "stop", new Usage(10, 5)));
        AgentLoop agent = loop(llm);

        String answer = agent.answer("hi");

        assertThat(answer).isEqualTo("Hello!");
        verify(store).saveAgentRun(runCaptor.capture());
        AgentRun run = runCaptor.getValue();
        assertThat(run.question()).isEqualTo("hi");
        assertThat(run.answer()).isEqualTo("Hello!");
        assertThat(run.stepsJson()).isEqualTo("[]");
        assertThat(run.tokensIn()).isEqualTo(10);
        assertThat(run.tokensOut()).isEqualTo(5);
    }

    @Test
    void toolCallThenAnswer() {
        AtomicInteger call = new AtomicInteger();
        LlmClient llm = fakeLlm((msgs, tools) -> {
            if (call.getAndIncrement() == 0) {
                return new LlmResponse(null,
                        List.of(new ToolCall("c1", "search_docs", "{\"query\":\"pan\"}")),
                        "tool_calls", new Usage(20, 10));
            }
            return new LlmResponse("Your PAN is on file.", List.of(), "stop", new Usage(30, 8));
        });
        AgentLoop agent = loop(llm, fakeSearchTool());

        String answer = agent.answer("find my PAN");

        assertThat(answer).isEqualTo("Your PAN is on file.");
        verify(store).saveAgentRun(runCaptor.capture());
        AgentRun run = runCaptor.getValue();
        assertThat(run.stepsJson()).isEqualTo("[\"search_docs\"]");
        assertThat(run.tokensIn()).isEqualTo(50);
        assertThat(run.tokensOut()).isEqualTo(18);
    }

    @Test
    void unknownToolReturnsErrorToModel() {
        AtomicInteger call = new AtomicInteger();
        LlmClient llm = fakeLlm((msgs, tools) -> {
            if (call.getAndIncrement() == 0) {
                return new LlmResponse(null,
                        List.of(new ToolCall("c1", "not_a_tool", "{}")),
                        "tool_calls", new Usage(10, 5));
            }
            return new LlmResponse("I don't have that tool.", List.of(), "stop", new Usage(15, 6));
        });
        AgentLoop agent = loop(llm, fakeSearchTool());

        String answer = agent.answer("test");

        assertThat(answer).isEqualTo("I don't have that tool.");
        // Model got a second turn (it wasn't crashed), so it answered
        verify(store).saveAgentRun(runCaptor.capture());
        assertThat(runCaptor.getValue().stepsJson()).isEqualTo("[\"not_a_tool\"]");
    }

    @Test
    void toolExceptionReturnsErrorToModel() {
        AtomicInteger call = new AtomicInteger();
        LlmClient llm = fakeLlm((msgs, tools) -> {
            if (call.getAndIncrement() == 0) {
                return new LlmResponse(null,
                        List.of(new ToolCall("c1", "boom", "{}")),
                        "tool_calls", new Usage(10, 5));
            }
            return new LlmResponse("Sorry, there was a problem.", List.of(), "stop", new Usage(15, 6));
        });
        AgentLoop agent = loop(llm, throwingTool());

        String answer = agent.answer("test");

        assertThat(answer).isEqualTo("Sorry, there was a problem.");
        verify(store).saveAgentRun(runCaptor.capture());
        assertThat(runCaptor.getValue().stepsJson()).isEqualTo("[\"boom\"]");
    }

    @Test
    void emptyResponseReturnsFallback() {
        LlmClient llm = fakeLlm((msgs, tools) -> new LlmResponse("", List.of(), "stop", new Usage(10, 0)));
        AgentLoop agent = loop(llm);

        String answer = agent.answer("test");

        assertThat(answer).contains("wasn't able to come up with a response");
        verify(store).saveAgentRun(any());
    }

    @Test
    void nullResponseReturnsFallback() {
        LlmClient llm = fakeLlm((msgs, tools) -> new LlmResponse(null, List.of(), "stop", new Usage(10, 0)));
        AgentLoop agent = loop(llm);

        String answer = agent.answer("test");

        assertThat(answer).contains("wasn't able to come up with a response");
    }

    @Test
    void maxStepsReturnsFallback() {
        LlmClient llm = fakeLlm((msgs, tools) -> new LlmResponse(null,
                List.of(new ToolCall("c" + System.nanoTime(), "search_docs", "{\"query\":\"x\"}")),
                "tool_calls", new Usage(5, 3)));
        AgentLoop agent = loop(llm, fakeSearchTool());

        String answer = agent.answer("loop forever");

        assertThat(answer).contains("couldn't finish");
        verify(store).saveAgentRun(runCaptor.capture());
        AgentRun run = runCaptor.getValue();
        assertThat(run.tokensIn()).isEqualTo(30);  // 5 * 6 steps
        assertThat(run.tokensOut()).isEqualTo(18);  // 3 * 6 steps
    }

    @Test
    void llmThrowsSavesRunAndReturnsFallback() {
        LlmClient llm = fakeLlm((msgs, tools) -> { throw new RuntimeException("API key expired"); });
        AgentLoop agent = loop(llm);

        String answer = agent.answer("test");

        assertThat(answer).contains("something went wrong");
        verify(store).saveAgentRun(runCaptor.capture());
        assertThat(runCaptor.getValue().tokensIn()).isZero();
    }

    @Test
    void usageAccumulatesAcrossSteps() {
        AtomicInteger call = new AtomicInteger();
        LlmClient llm = fakeLlm((msgs, tools) -> {
            int n = call.getAndIncrement();
            if (n < 2) {
                return new LlmResponse(null,
                        List.of(new ToolCall("c" + n, "search_docs", "{\"query\":\"q\"}")),
                        "tool_calls", new Usage(100, 50));
            }
            return new LlmResponse("Done.", List.of(), "stop", new Usage(100, 50));
        });
        AgentLoop agent = loop(llm, fakeSearchTool());

        agent.answer("test");

        verify(store).saveAgentRun(runCaptor.capture());
        AgentRun run = runCaptor.getValue();
        assertThat(run.tokensIn()).isEqualTo(300);   // 100 * 3 calls
        assertThat(run.tokensOut()).isEqualTo(150);   // 50 * 3 calls
        assertThat(run.stepsJson()).isEqualTo("[\"search_docs\",\"search_docs\"]");
    }
}
