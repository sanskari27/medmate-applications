package in.medmate.pharmacy_server.requests;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class MedicineRequestRulesTest {

    private final ObjectMapper json = new ObjectMapper();
    private final Instant now = Instant.parse("2026-11-28T12:00:00Z");

    @Test
    void acceptsAnAsapRequest() throws Exception {
        MedicineRequestRules.Draft draft = MedicineRequestRules.draft(
                json.readTree(
                        """
                        {
                          "name": " Thyronorm 50 ",
                          "details": "  ",
                          "qty": 1,
                          "prescription": "unsure",
                          "timing": "asap",
                          "addressId": "11111111-1111-1111-1111-111111111111",
                          "phone": "9845012345"
                        }
                        """),
                now);
        assertThat(draft.problem()).isNull();
        assertThat(draft.name()).isEqualTo("Thyronorm 50");
        assertThat(draft.details()).isNull();
        assertThat(draft.phone()).isEqualTo("+919845012345");
        assertThat(draft.neededAt()).isNull();
    }

    @Test
    void requiresALaterTimeWhenScheduled() throws Exception {
        MedicineRequestRules.Draft past = MedicineRequestRules.draft(
                json.readTree(
                        """
                        {
                          "name": "Thyronorm",
                          "qty": 1,
                          "prescription": "required",
                          "timing": "scheduled",
                          "neededAt": "2026-11-28T11:00:00Z",
                          "addressId": "11111111-1111-1111-1111-111111111111",
                          "phone": "+919845012345"
                        }
                        """),
                now);
        assertThat(past.problem()).isEqualTo("Choose a later delivery time");
    }

    @Test
    void parsesCompleteAndReject() throws Exception {
        MedicineRequestRules.Decision completed =
                MedicineRequestRules.decision(json.readTree("{\"decision\":\"complete\",\"productId\":\" IN1 \"}"));
        assertThat(completed.kind()).isEqualTo("complete");
        assertThat(completed.productId()).isEqualTo("IN1");
        assertThat(MedicineRequestRules.decision(json.readTree("{\"decision\":\"complete\"}"))
                        .problem())
                .isEqualTo("Choose a medicine");
        assertThat(MedicineRequestRules.mergedQty(98, 4)).isEqualTo(99);
        MedicineRequestRules.Decision rejected =
                MedicineRequestRules.decision(json.readTree("{\"decision\":\"reject\",\"reason\":\"Out of stock\"}"));
        assertThat(rejected.reason()).isEqualTo("Out of stock");
        assertThat(MedicineRequestRules.decision(json.readTree("{\"decision\":\"approve\"}"))
                        .problem())
                .isEqualTo("Decision is not recognised");
        assertThat(MedicineRequestRules.statusFilter("completed")).isEqualTo("completed");
        assertThat(MedicineRequestRules.statusFilter("open")).isEmpty();
    }
}
