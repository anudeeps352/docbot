package dev.anudeep.docbot.ingest;

import java.util.EnumMap;
import java.util.Map;

/** Count of files per outcome for one ingest run. */
public record IngestReport(Map<Ingester.Outcome, Integer> counts) {

    public IngestReport {
        counts = Map.copyOf(counts);
    }

    public int count(Ingester.Outcome outcome) {
        return counts.getOrDefault(outcome, 0);
    }

    static IngestReport of(Iterable<Ingester.Outcome> outcomes) {
        Map<Ingester.Outcome, Integer> m = new EnumMap<>(Ingester.Outcome.class);
        outcomes.forEach(o -> m.merge(o, 1, Integer::sum));
        return new IngestReport(m);
    }
}
