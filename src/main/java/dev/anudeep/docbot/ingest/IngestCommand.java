package dev.anudeep.docbot.ingest;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * One-shot ingest: {@code mvn spring-boot:run -Dspring-boot.run.arguments=ingest}.
 * Processes the folder once and exits (exit code 1 if any file failed). Without the
 * {@code ingest} argument it does nothing.
 */
@Component
public class IngestCommand implements ApplicationRunner {

    private final Ingester ingester;
    private final ConfigurableApplicationContext context;

    public IngestCommand(Ingester ingester, ConfigurableApplicationContext context) {
        this.ingester = ingester;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.getNonOptionArgs().contains("ingest")) {
            return;
        }
        IngestReport report = ingester.ingestAll();
        int code = report.count(Ingester.Outcome.FAILED) > 0 ? 1 : 0;
        System.exit(SpringApplication.exit(context, () -> code));
    }
}
