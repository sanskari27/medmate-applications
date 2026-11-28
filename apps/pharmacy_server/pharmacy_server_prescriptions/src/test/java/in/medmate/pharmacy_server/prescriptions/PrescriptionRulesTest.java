package in.medmate.pharmacy_server.prescriptions;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PrescriptionRulesTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void acceptsPdfAndImagesOnly() {
        assertThat(PrescriptionRules.contentType("application/pdf")).isEqualTo("application/pdf");
        assertThat(PrescriptionRules.contentType("image/jpeg; charset=binary")).isEqualTo("image/jpeg");
        assertThat(PrescriptionRules.contentType("image/png")).isEqualTo("image/png");
        assertThat(PrescriptionRules.contentType("image/webp")).isEqualTo("image/webp");
        assertThat(PrescriptionRules.contentType("text/plain")).isNull();
        assertThat(PrescriptionRules.contentType(null)).isNull();
    }

    @Test
    void keepsASafeFileName() {
        assertThat(PrescriptionRules.fileName("../rx.pdf")).isEqualTo("rx.pdf");
        assertThat(PrescriptionRules.fileName("  ")).isEqualTo("prescription");
        assertThat(PrescriptionRules.fileName(null)).isEqualTo("prescription");
        assertThat(PrescriptionRules.fileName("a".repeat(130))).hasSize(120);
    }

    @Test
    void parsesApproveAndReject() throws Exception {
        PrescriptionRules.Decision rejected =
                PrescriptionRules.decision(json.readTree("{\"decision\":\"reject\",\"reason\":\"Blurry\"}"));
        assertThat(rejected.problem()).isNull();
        assertThat(rejected.kind()).isEqualTo("reject");
        assertThat(rejected.reason()).isEqualTo("Blurry");

        PrescriptionRules.Decision approved = PrescriptionRules.decision(
                json.readTree("{\"decision\":\"approve\",\"lines\":[{\"productId\":\"IN1\",\"qty\":2}]}"));
        assertThat(approved.problem()).isNull();
        assertThat(approved.lines()).containsExactly(new PrescriptionRules.Line("IN1", 2));

        assertThat(PrescriptionRules.decision(json.readTree("{\"decision\":\"approve\",\"lines\":[]}"))
                        .problem())
                .isEqualTo("Choose at least one medicine");
        assertThat(PrescriptionRules.decision(json.readTree("{\"decision\":\"reject\",\"reason\":\" \"}"))
                        .problem())
                .isEqualTo("A rejection reason is required");
        assertThat(PrescriptionRules.decision(
                                json.readTree(
                                        "{\"decision\":\"approve\",\"lines\":[{\"productId\":\"IN1\",\"qty\":1},{\"productId\":\"IN1\",\"qty\":2}]}"))
                        .problem())
                .isEqualTo("Each medicine is listed once");
    }

    @Test
    void stockAndQuantityRules() {
        assertThat(PrescriptionRules.unstocked(List.of("IN1", "OUT1"), Set.of("IN1")))
                .containsExactly("OUT1");
        assertThat(PrescriptionRules.reviewProblem("pending")).isNull();
        assertThat(PrescriptionRules.reviewProblem("approved")).isEqualTo("This prescription is already reviewed");
        assertThat(PrescriptionRules.mergedQty(98, 5)).isEqualTo(99);
        assertThat(PrescriptionRules.mergedQty(1, 2)).isEqualTo(3);
        assertThat(PrescriptionRules.statusFilter("pending")).isEqualTo("pending");
        assertThat(PrescriptionRules.statusFilter("later")).isEmpty();
        assertThat(PrescriptionRules.statusFilter(null)).isNull();
    }
}
