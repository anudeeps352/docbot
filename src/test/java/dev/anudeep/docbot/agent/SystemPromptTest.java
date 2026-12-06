package dev.anudeep.docbot.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class SystemPromptTest {

    @Test
    void fillsInTodaysDate() {
        String prompt = SystemPrompt.forDate(LocalDate.of(2026, 12, 6));
        assertThat(prompt).contains("Today is 2026-12-06.").doesNotContain("{today}").contains("not indexed");
    }
}
