package dev.anudeep.docbot.llm;

import java.util.List;

/** Every LLM call goes through this interface; the provider is chosen by {@code docbot.llm.provider}. */
public interface LlmClient {

    /** One chat turn with tool calling. Pass an empty list for no tools. */
    LlmResponse chat(List<Message> messages, List<ToolSpec> tools);

    /**
     * Vision call: sends one image plus a prompt, returns the model's text (expected to be JSON).
     *
     * @param mimeType image type, e.g. {@code image/jpeg}. PDFs must be rendered to images first.
     */
    String extract(byte[] image, String mimeType, String prompt);

    /** Model id, for logs and {@code agent_runs}. */
    String model();
}
