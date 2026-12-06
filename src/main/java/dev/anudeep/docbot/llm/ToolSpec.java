package dev.anudeep.docbot.llm;

/**
 * A tool as advertised to the model.
 *
 * @param parametersSchema JSON Schema of the arguments object, as a JSON string
 */
public record ToolSpec(String name, String description, String parametersSchema) {}
