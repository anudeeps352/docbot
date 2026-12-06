package dev.anudeep.docbot.ingest;

import dev.anudeep.docbot.config.DocbotProperties;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Stage 1 privacy guard. The doc type is only known after extraction, and in Stage 1 extraction
 * is a cloud call, so files whose <em>name</em> suggests a type in
 * {@code docbot.privacy.local-only-types} are never sent. A sensitive file with a neutral name
 * (e.g. {@code IMG_2031.jpg}) is NOT caught: name such files clearly.
 *
 * <p>Long distinctive words (aadhaar, passport) match anywhere in the name; short ones (pan)
 * must be a whole word, so "company" or "japan" don't match.
 */
@Component
public class LocalOnlyNameRule {

    /** Whole-word keywords per type. */
    private static final Map<String, Set<String>> WORDS = Map.of(
            "pan", Set.of("pan", "pancard", "epan"),
            "voter_id", Set.of("epic"),
            "bank", Set.of("bank", "sbi", "hdfc", "icici", "axis", "ifsc"));

    /** Substring keywords per type. */
    private static final Map<String, Set<String>> SUBSTRINGS = Map.of(
            "aadhaar", Set.of("aadhaar", "aadhar", "adhaar", "adhar", "uidai"),
            "passport", Set.of("passport"),
            "voter_id", Set.of("voter", "elector", "election"),
            "bank", Set.of("passbook", "cheque", "bankstatement"));

    private static final Map<String, String> LABELS = Map.of(
            "pan", "PAN card", "aadhaar", "Aadhaar card", "passport", "Passport",
            "voter_id", "Voter ID card", "bank", "Bank document");

    private final List<String> localOnlyTypes;

    @Autowired
    public LocalOnlyNameRule(DocbotProperties props) {
        this(props.privacy() == null || props.privacy().localOnlyTypes() == null
                ? List.of() : props.privacy().localOnlyTypes());
    }

    LocalOnlyNameRule(List<String> localOnlyTypes) {
        this.localOnlyTypes = localOnlyTypes.stream()
                .map(t -> t.trim().toLowerCase(Locale.ROOT)).filter(t -> !t.isEmpty()).toList();
    }

    /** The local-only doc type this file name points to, if any. */
    public Optional<String> match(String fileName) {
        if (fileName == null) {
            return Optional.empty();
        }
        // Split camelCase and letter/digit boundaries before lower-casing: "MyPanCard2020" -> my pan card 2020
        String spaced = fileName
                .replaceAll("(?<=\\p{Ll})(?=\\p{Lu})", " ")
                .replaceAll("(?<=\\p{Lu})(?=\\p{Lu}\\p{Ll})", " ")
                .replaceAll("(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})", " ")
                .toLowerCase(Locale.ROOT);
        String squashed = fileName.toLowerCase(Locale.ROOT);
        // Also keep the words before camel-splitting: "PANcard" splits wrongly into "PA Ncard".
        Set<String> words = new HashSet<>(Arrays.asList(spaced.split("[^\\p{L}\\p{N}]+")));
        words.addAll(Arrays.asList(squashed.split("[^\\p{L}\\p{N}]+")));

        for (String type : localOnlyTypes) {
            Set<String> w = WORDS.getOrDefault(type, Set.of());
            Set<String> s = SUBSTRINGS.getOrDefault(type, Set.of());
            if (w.isEmpty() && s.isEmpty()) {
                w = Set.of(type); // a type we have no keywords for: match its own name as a word
            }
            if (w.stream().anyMatch(words::contains) || s.stream().anyMatch(squashed::contains)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }

    public boolean isLocalOnly(String docType) {
        return docType != null && localOnlyTypes.contains(docType.toLowerCase(Locale.ROOT));
    }

    /** Human title for a type, e.g. {@code pan} -> "PAN card". */
    public static String label(String docType) {
        return LABELS.getOrDefault(docType,
                docType.isEmpty() ? docType : Character.toUpperCase(docType.charAt(0)) + docType.substring(1));
    }
}
