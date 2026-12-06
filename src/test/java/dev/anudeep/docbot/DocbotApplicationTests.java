package dev.anudeep.docbot;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = "docbot.db.path=target/test-docbot.db")
class DocbotApplicationTests {

    @Test
    void contextLoads() {
    }
}
