package dev.anudeep.docbot.llm;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * DeepSeek over plain HTTP, using the OpenAI-compatible {@code POST /chat/completions} endpoint.
 * No SDK on purpose: the request and response JSON are the thing to learn here.
 *
 * <p>Logs only the model, latency and token counts, never message content.
 */
public class DeepSeekClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(DeepSeekClient.class);
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");

    private final HttpClient http;
    private final ObjectMapper json = JsonMapper.builder().build();
    private final URI endpoint;
    private final String apiKey;
    private final String model;
    private final Duration timeout;

    public DeepSeekClient(String baseUrl, String apiKey, String model) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                baseUrl, apiKey, model, Duration.ofSeconds(120));
    }

    DeepSeekClient(HttpClient http, String baseUrl, String apiKey, String model, Duration timeout) {
        this.http = http;
        this.endpoint = URI.create(stripTrailingSlash(baseUrl) + "/chat/completions");
        this.apiKey = apiKey;
        this.model = model;
        this.timeout = timeout;
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public LlmResponse chat(List<Message> messages, List<ToolSpec> tools) {
        ObjectNode body = baseRequest();
        ArrayNode msgs = body.putArray("messages");
        for (Message m : messages) {
            msgs.add(toJson(m));
        }
        if (tools != null && !tools.isEmpty()) {
            ArrayNode toolsJson = body.putArray("tools");
            for (ToolSpec t : tools) {
                ObjectNode fn = toolsJson.addObject().put("type", "function").putObject("function");
                fn.put("name", t.name());
                fn.put("description", t.description());
                fn.set("parameters", parse(t.parametersSchema(), "schema of tool " + t.name()));
            }
        }
        return parseResponse(post(body));
    }

    @Override
    public String extract(byte[] image, String mimeType, String prompt) {
        String type = mimeType == null ? "" : mimeType.toLowerCase(Locale.ROOT);
        if (!IMAGE_TYPES.contains(type)) {
            throw new IllegalArgumentException("DeepSeek vision accepts JPEG, PNG, GIF or WebP, not " + mimeType);
        }
        ObjectNode body = baseRequest();
        ArrayNode content = body.putArray("messages").addObject().put("role", "user").putArray("content");
        content.addObject().put("type", "text").put("text", prompt);
        content.addObject().put("type", "image_url").putObject("image_url")
                .put("url", "data:" + type + ";base64," + Base64.getEncoder().encodeToString(image));
        LlmResponse response = parseResponse(post(body));
        if (response.content() == null) {
            throw new LlmException("Vision call returned no content (finish_reason=" + response.finishReason() + ")");
        }
        return response.content();
    }

    // --- request building ---

    private ObjectNode baseRequest() {
        ObjectNode body = json.createObjectNode();
        body.put("model", model);
        // DeepSeek enables thinking mode by default; keep it off so tool calling stays the plain
        // OpenAI-style flow and responses stay cheap.
        body.putObject("thinking").put("type", "disabled");
        return body;
    }

    private ObjectNode toJson(Message m) {
        ObjectNode node = json.createObjectNode();
        node.put("role", m.role().name().toLowerCase(Locale.ROOT));
        switch (m.role()) {
            case SYSTEM, USER -> node.put("content", m.content());
            case ASSISTANT -> {
                node.put("content", m.content()); // null is allowed alongside tool_calls
                if (!m.toolCalls().isEmpty()) {
                    ArrayNode calls = node.putArray("tool_calls");
                    for (ToolCall c : m.toolCalls()) {
                        ObjectNode call = calls.addObject().put("id", c.id()).put("type", "function");
                        call.putObject("function").put("name", c.name()).put("arguments", c.argumentsJson());
                    }
                }
            }
            case TOOL -> node.put("tool_call_id", m.toolCallId()).put("content", m.content());
        }
        return node;
    }

    // --- HTTP ---

    private String post(ObjectNode body) {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        long start = System.nanoTime();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new LlmException("DeepSeek request failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("DeepSeek request interrupted", e);
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        if (response.statusCode() / 100 != 2) {
            log.warn("DeepSeek call failed: model={} status={} latencyMs={}", model, response.statusCode(), ms);
            throw new LlmException("DeepSeek returned HTTP " + response.statusCode() + ": " + truncate(response.body(), 300));
        }
        log.debug("DeepSeek call ok: model={} latencyMs={}", model, ms);
        return response.body();
    }

    // --- response parsing ---

    LlmResponse parseResponse(String body) {
        JsonNode root = parse(body, "response");
        JsonNode choice = root.path("choices").path(0);
        if (choice.isMissingNode()) {
            throw new LlmException("DeepSeek response has no choices");
        }
        JsonNode message = choice.path("message");

        List<ToolCall> calls = new ArrayList<>();
        for (JsonNode c : message.path("tool_calls")) {
            JsonNode fn = c.path("function");
            calls.add(new ToolCall(c.path("id").asString(), fn.path("name").asString(), fn.path("arguments").asString("{}")));
        }
        JsonNode u = root.path("usage");
        Usage usage = new Usage(u.path("prompt_tokens").asInt(0), u.path("completion_tokens").asInt(0));
        log.info("LLM usage: model={} in={} out={} toolCalls={}", model, usage.inputTokens(), usage.outputTokens(), calls.size());

        JsonNode content = message.path("content");
        return new LlmResponse(content.isNull() || content.isMissingNode() ? null : content.asString(),
                calls, choice.path("finish_reason").asString(null), usage);
    }

    private JsonNode parse(String text, String what) {
        try {
            return json.readTree(text);
        } catch (JacksonException e) {
            throw new LlmException("Could not parse " + what + " as JSON", e);
        }
    }

    private static String stripTrailingSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
