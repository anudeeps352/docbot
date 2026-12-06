package dev.anudeep.docbot.tools;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hides ID numbers in anything the model sees, keeping the last 4 characters
 * ({@code ABCDE1234F} -> {@code XXXXXX234F}).
 */
public final class Masking {

    private static final Pattern PAN = Pattern.compile("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b");
    /** 8+ digits, optionally space-separated (Aadhaar "1234 5678 9012"). Hyphens excluded so dates survive. */
    private static final Pattern LONG_NUMBER = Pattern.compile("\\b\\d(?:\\s?\\d){7,}\\b");

    private Masking() {}

    /** Masks a whole value known to be an ID number: every letter/digit except the last 4 becomes X. */
    public static String maskId(String value) {
        if (value == null) {
            return null;
        }
        int alnum = (int) value.chars().filter(Character::isLetterOrDigit).count();
        int toMask = alnum - 4;
        StringBuilder out = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            if (Character.isLetterOrDigit(c) && toMask > 0) {
                out.append('X');
                toMask--;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Masks ID-looking substrings (PAN numbers, long digit runs) inside free text. */
    public static String maskText(String text) {
        if (text == null) {
            return null;
        }
        return replace(LONG_NUMBER, replace(PAN, text));
    }

    private static String replace(Pattern p, String text) {
        Matcher m = p.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(maskId(m.group())));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
