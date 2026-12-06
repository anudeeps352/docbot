package dev.anudeep.docbot.agent;

import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Console mode: ask the agent one question from the terminal and print the answer, then exit.
 * {@code mvn spring-boot:run "-Dspring-boot.run.arguments=ask what is my date of birth"}
 */
@Component
public class AskCommand implements ApplicationRunner {

    private final ObjectProvider<Agent> agent;
    private final ConfigurableApplicationContext context;

    public AskCommand(ObjectProvider<Agent> agent, ConfigurableApplicationContext context) {
        this.agent = agent;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> words = args.getNonOptionArgs();
        if (words.isEmpty() || !words.get(0).equals("ask")) {
            return;
        }
        String question = String.join(" ", words.subList(1, words.size())).strip();
        Agent a = agent.getIfAvailable();
        int code = 0;
        if (question.isEmpty()) {
            System.out.println("Usage: ask <question>");
            code = 2;
        } else if (a == null) {
            System.out.println("No Agent bean yet: write AgentLoop (a @Component that implements Agent).");
            code = 1;
        } else {
            System.out.println("\nQ: " + question + "\nA: " + a.answer(question) + "\n");
        }
        int exit = code;
        System.exit(SpringApplication.exit(context, () -> exit));
    }
}
