package dev.anudeep.docbot.ingest;

import dev.anudeep.docbot.llm.LlmClient;
import java.util.Set;
import org.springframework.stereotype.Component;

/** One file -> cloud vision model -> {@link ExtractionResult}. The Stage 1 extractor. */
@Component
public class VisionExtractor {

    public static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");
    public static final String PDF = "application/pdf";

    static final String PROMPT = """
            You are reading one personal document from India: an ID card, marksheet, payslip, bill or certificate.
            Reply with ONLY a JSON object, no prose and no code fences, with exactly these keys:
            {
              "doc_type": one of "pan", "aadhaar", "passport", "voter_id", "bank", "marksheet", "payslip", "bill",
                          "certificate", "other" ("voter_id" = Elector Photo Identity Card; "bank" = passbook,
                          bank statement or account letter),
              "title": a short human title, e.g. "Class 10 marksheet" or "March 2025 payslip",
              "holder_name": the person's name as printed, or null,
              "doc_number": the main ID, registration, roll or account number as printed, or null,
              "issue_date": "YYYY-MM-DD" or null,
              "expiry_date": "YYYY-MM-DD" or null,
              "summary": one sentence describing the document. Do not include any ID or account numbers in it,
              "other_fields": an object of other useful values as strings, e.g. "employer", "net_pay", "board",
                              "percentage", "amount_due", "due_date"; dates as "YYYY-MM-DD"
            }
            Use null for anything not clearly visible. Do not guess.
            """;

    private final LlmClient llm;

    public VisionExtractor(LlmClient llm) {
        this.llm = llm;
    }

    public static boolean supports(String mimeType) {
        return IMAGE_TYPES.contains(mimeType) || PDF.equals(mimeType);
    }

    public ExtractionResult extract(byte[] content, String mimeType) {
        byte[] image = content;
        String imageType = mimeType;
        if (PDF.equals(mimeType)) {
            image = PdfRenderer.firstPageAsPng(content);
            imageType = "image/png";
        } else if (!IMAGE_TYPES.contains(mimeType)) {
            throw new ExtractionException("Unsupported file type " + mimeType);
        }
        return ExtractionResult.fromJson(llm.extract(image, imageType, PROMPT));
    }

    /** For {@code documents.extractor}. */
    public String name() {
        return "vision:" + llm.model();
    }
}
