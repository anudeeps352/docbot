package dev.anudeep.docbot.tools;

import dev.anudeep.docbot.llm.ToolSpec;

/**
 * Something the agent can call. The model sees {@link #name}, {@link #description} and
 * {@link #parametersSchema}; it never sees the code.
 *
 * <p>Contract: {@link #execute} returns a compact JSON string. Bad arguments (missing, wrong type,
 * unparseable JSON from the model) produce {@code {"error": "..."}} instead of an exception, so the
 * model can read the problem and retry. Other failures (database down, Drive error) may throw.
 */
public interface Tool {

    String name();

    String description();

    /** JSON Schema of the arguments object. */
    String parametersSchema();

    /** Runs the tool with the model's arguments (a JSON object string). */
    String execute(String argumentsJson);

    default ToolSpec spec() {
        return new ToolSpec(name(), description(), parametersSchema());
    }
}
