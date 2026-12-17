package dev.anudeep.docbot.evals;

import java.nio.file.Path;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import dev.anudeep.docbot.DocbotApplication;
import dev.anudeep.docbot.agent.Agent;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

public class EvalRunner {

    record EvalQuestion(String q, String expectContains, String expectTool,
            String expectDocType, Boolean expectNotFound, String note) {
    }

    private static final Logger log = LoggerFactory.getLogger(EvalRunner.class);

    public static void main(String[] args) throws Exception {
        ConfigurableApplicationContext context = SpringApplication.run(DocbotApplication.class, args);
        Agent agent = context.getBean(Agent.class);

        JsonMapper mapper = JsonMapper.builder()
                .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .build();
        List<EvalQuestion> questions = mapper.readValue(
                Path.of("evals/questions.json").toFile(),
                mapper.getTypeFactory().constructCollectionType(List.class, EvalQuestion.class));

        int passed = 0;
        int total = questions.size();

        for (EvalQuestion q : questions) {
            String answer = agent.answer(q.q());
            boolean pass = false;

            if (q.expectContains() != null) {
                pass = answer.toLowerCase().contains(q.expectContains().toLowerCase());
            } else if (q.expectNotFound() != null && q.expectNotFound()) {
                String lower = answer.toLowerCase();
                pass = lower.contains("not found")
                        || lower.contains("don't have")
                        || lower.contains("couldn't find")
                        || lower.contains("not indexed")
                        || lower.contains("no document")
                        || lower.contains("is not indexed")
                        || lower.contains("no aadhaar")
                        || lower.contains("no passport");
            } else if (q.expectTool() != null) {
                pass = !answer.toLowerCase().contains("not found")
                        && !answer.toLowerCase().contains("couldn't find");
            }

            if (pass) {
                passed++;
                log.info("PASS: {}", q.q());
            } else {
                log.warn("FAIL: {}", q.q());
                log.warn("  Answer: {}", answer.substring(0, Math.min(answer.length(), 200)));
            }
        }

        log.info("Score: {}/{}", passed, total);
        context.close();
    }
}
