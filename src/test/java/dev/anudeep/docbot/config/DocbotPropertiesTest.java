package dev.anudeep.docbot.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
        "docbot.db.path=target/test-docbot.db",
        "docbot.telegram.owner-id=42",
        "docbot.privacy.local-only-types=aadhaar,pan"})
class DocbotPropertiesTest {

    @Autowired DocbotProperties props;

    @Test
    void bindsDefaultsAndOverrides() {
        assertThat(props.telegram().ownerId()).isEqualTo(42L);
        assertThat(props.llm().provider()).isEqualTo("deepseek");
        assertThat(props.llm().baseUrl()).isEqualTo("https://api.deepseek.com");
        assertThat(props.llm().model()).isEqualTo("deepseek-flash");
        assertThat(props.db().path()).isEqualTo("target/test-docbot.db");
        assertThat(props.privacy().localOnlyTypes()).containsExactly("aadhaar", "pan");
    }
}
