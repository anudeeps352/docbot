package dev.anudeep.docbot.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LocalOnlyNameRuleTest {

    private final LocalOnlyNameRule rule = new LocalOnlyNameRule(List.of("aadhaar", "pan", "passport"));

    @ParameterizedTest
    @CsvSource({
            "PAN.jpg, pan", "my_pan_card.pdf, pan", "MyPanCard.png, pan", "PANcard.jpg, pan", "pan2020.jpg, pan",
            "e-PAN.pdf, pan", "Aadhaar front.jpg, aadhaar", "aadhar_back.jpeg, aadhaar", "eAadhaar.pdf, aadhaar",
            "passport-2031.pdf, passport", "MyPassportScan.jpg, passport"})
    void matchesSensitiveNames(String name, String type) {
        assertThat(rule.match(name)).contains(type);
    }

    @ParameterizedTest
    @ValueSource(strings = {"company_payslip.pdf", "japan_trip_bill.pdf", "panel_certificate.jpg",
            "10th marksheet.jpg", "IMG_2031.jpg", "Electricity bill March.pdf"})
    void ignoresOtherNames(String name) {
        assertThat(rule.match(name)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PAN.jpg", "passport.pdf"})
    void onlyConfiguredTypesCount(String name) {
        assertThat(new LocalOnlyNameRule(List.of("aadhaar")).match(name)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"voter_id.jpg, voter", "Voter card.jpg, voter"})
    void unknownTypeMatchesItsOwnName(String name, String type) {
        assertThat(new LocalOnlyNameRule(List.of("voter")).match(name)).contains(type);
    }
}
