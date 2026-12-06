package dev.anudeep.docbot.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Talks to a local fake server: checks the request JSON we send and the parsing of replies. */
class DeepSeekClientTest {

    private HttpServer server;
    private final AtomicReference<String> lastRequest = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String reply = "{}";
    private DeepSeekClient client;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", ex -> {
            lastRequest.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            lastAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
            byte[] out = reply.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        client = new DeepSeekClient(HttpClient.newHttpClient(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/", "test-key", "deepseek-flash",
                Duration.ofSeconds(5));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private JsonNode sent() {
        return JsonMapper.builder().build().readTree(lastRequest.get());
    }

    @Test
    void parsesToolCallsAndSendsOpenAiStyleRequest() {
        reply = """
                {"choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","content":null,
                  "tool_calls":[{"id":"call_1","type":"function",
                    "function":{"name":"search_docs","arguments":"{\\"query\\":\\"pan\\"}"}}]}}],
                 "usage":{"prompt_tokens":100,"completion_tokens":20}}
                """;
        ToolSpec search = new ToolSpec("search_docs", "Search documents",
                "{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\"}},\"required\":[\"query\"]}");

        LlmResponse r = client.chat(List.of(Message.system("rules"), Message.user("send my PAN")), List.of(search));

        assertThat(r.hasToolCalls()).isTrue();
        assertThat(r.content()).isNull();
        assertThat(r.toolCalls()).containsExactly(new ToolCall("call_1", "search_docs", "{\"query\":\"pan\"}"));
        assertThat(r.finishReason()).isEqualTo("tool_calls");
        assertThat(r.usage()).isEqualTo(new Usage(100, 20));

        JsonNode req = sent();
        assertThat(lastAuth.get()).isEqualTo("Bearer test-key");
        assertThat(req.path("model").asString()).isEqualTo("deepseek-flash");
        assertThat(req.path("thinking").path("type").asString()).isEqualTo("disabled");
        assertThat(req.path("messages").get(0).path("role").asString()).isEqualTo("system");
        assertThat(req.path("messages").get(1).path("content").asString()).isEqualTo("send my PAN");
        JsonNode fn = req.path("tools").get(0).path("function");
        assertThat(fn.path("name").asString()).isEqualTo("search_docs");
        assertThat(fn.path("parameters").path("required").get(0).asString()).isEqualTo("query");
    }

    @Test
    void serializesAssistantToolCallsAndToolResults() {
        reply = """
                {"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"Here it is."}}],
                 "usage":{"prompt_tokens":1,"completion_tokens":1}}
                """;
        ToolCall call = new ToolCall("call_1", "search_docs", "{\"query\":\"pan\"}");

        LlmResponse r = client.chat(List.of(
                Message.user("send my PAN"),
                Message.assistant(null, List.of(call)),
                Message.toolResult("call_1", "[{\"id\":1}]")), List.of());

        assertThat(r.content()).isEqualTo("Here it is.");
        assertThat(r.hasToolCalls()).isFalse();

        JsonNode msgs = sent().path("messages");
        JsonNode assistant = msgs.get(1);
        assertThat(assistant.path("role").asString()).isEqualTo("assistant");
        assertThat(assistant.path("tool_calls").get(0).path("function").path("arguments").asString())
                .isEqualTo("{\"query\":\"pan\"}");
        JsonNode tool = msgs.get(2);
        assertThat(tool.path("role").asString()).isEqualTo("tool");
        assertThat(tool.path("tool_call_id").asString()).isEqualTo("call_1");
        assertThat(sent().has("tools")).isFalse();
    }

    @Test
    void extractSendsImageAsDataUrl() {
        reply = """
                {"choices":[{"finish_reason":"stop","message":{"content":"{\\"doc_type\\":\\"pan\\"}"}}]}
                """;

        String out = client.extract(new byte[] {1, 2, 3}, "image/png", "Extract fields as JSON");

        assertThat(out).isEqualTo("{\"doc_type\":\"pan\"}");
        JsonNode content = sent().path("messages").get(0).path("content");
        assertThat(content.get(0).path("text").asString()).isEqualTo("Extract fields as JSON");
        assertThat(content.get(1).path("image_url").path("url").asString()).isEqualTo("data:image/png;base64,AQID");
    }

    @Test
    void extractRejectsPdf() {
        assertThatThrownBy(() -> client.extract(new byte[] {1}, "application/pdf", "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void non2xxBecomesLlmException() {
        status = 401;
        reply = "{\"error\":{\"message\":\"bad key\"}}";
        assertThatThrownBy(() -> client.chat(List.of(Message.user("hi")), List.of()))
                .isInstanceOf(LlmException.class)
                .hasMessageContaining("401");
    }

    @Test
    void unparseableBodyBecomesLlmException() {
        reply = "not json";
        assertThatThrownBy(() -> client.chat(List.of(Message.user("hi")), List.of()))
                .isInstanceOf(LlmException.class);
    }
}
