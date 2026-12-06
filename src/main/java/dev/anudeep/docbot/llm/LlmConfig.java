package dev.anudeep.docbot.llm;

import dev.anudeep.docbot.config.DocbotProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks the {@link LlmClient} implementation from {@code docbot.llm.provider}. */
@Configuration
public class LlmConfig {

    @Bean
    LlmClient llmClient(DocbotProperties props) {
        DocbotProperties.Llm llm = props.llm();
        return switch (llm.provider()) {
            case "deepseek" -> new DeepSeekClient(llm.baseUrl(), llm.apiKey(), llm.model());
            default -> throw new IllegalStateException(
                    "Unsupported docbot.llm.provider '" + llm.provider() + "' (supported so far: deepseek)");
        };
    }
}
