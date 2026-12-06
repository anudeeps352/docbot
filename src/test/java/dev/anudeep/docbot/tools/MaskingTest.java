package dev.anudeep.docbot.tools;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** All numbers are synthetic. */
class MaskingTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ABCDE1234F|XXXXXX234F", "1234 5678 9012|XXXX XXXX 9012", "K1234567|XXXX4567", "123|123", "|"})
    void maskIdKeepsLast4(String in, String out) {
        assertThat(Masking.maskId(in)).isEqualTo(out);
    }

    @Test
    void maskTextHidesIdsButKeepsDatesAndAmounts() {
        String text = "PAN ABCDE1234F, Aadhaar 1234 5678 9012, issued 2021-03-15, net pay 52000, phone 9876543210";
        assertThat(Masking.maskText(text)).isEqualTo(
                "PAN XXXXXX234F, Aadhaar XXXX XXXX 9012, issued 2021-03-15, net pay 52000, phone XXXXXX3210");
    }
}
