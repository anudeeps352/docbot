package dev.anudeep.docbot.tools;

import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Small JSON helpers shared by tools. */
final class ToolJson {

    static final ObjectMapper JSON = JsonMapper.builder().build();

    private ToolJson() {}

    /** The model's arguments as an object, or empty if they aren't a JSON object. */
    static Optional<JsonNode> parseArgs(String argumentsJson) {
        if (argumentsJson == null || argumentsJson.isBlank()) {
            return Optional.of(JSON.createObjectNode());
        }
        try {
            JsonNode node = JSON.readTree(argumentsJson);
            return node.isObject() ? Optional.of(node) : Optional.empty();
        } catch (JacksonException e) {
            return Optional.empty();
        }
    }

    /** A document id argument; models sometimes send numbers as strings ("3"), so accept both. */
    static java.util.OptionalLong docId(JsonNode args, String name) {
        JsonNode id = args.path(name);
        if (id.isIntegralNumber() || (id.isString() && id.asString().matches("\\d{1,18}"))) {
            return java.util.OptionalLong.of(id.asLong());
        }
        return java.util.OptionalLong.empty();
    }

    static String error(String message) {
        return JSON.createObjectNode().put("error", message).toString();
    }

    /** Puts the value only if it is not null, to keep results compact. */
    static ObjectNode putIfPresent(ObjectNode node, String name, String value) {
        if (value != null) {
            node.put(name, value);
        }
        return node;
    }
}
