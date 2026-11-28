package in.medmate.pharmacy_server.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProfileRulesTest {

    private final ObjectMapper json = new ObjectMapper();
    private final LocalDate today = LocalDate.of(2026, 11, 29);

    @Test
    void aCompleteProfileIsAcceptedAndListsRoundTrip() {
        ObjectNode body = sheet();
        ProfileRules.Prepared prepared = ProfileRules.prepare(body, today);
        assertThat(prepared.problem()).isNull();
        assertThat(prepared.values().displayName()).isEqualTo("Priya Sharma");
        assertThat(prepared.values().email()).isEqualTo("priya@example.com");
        assertThat(prepared.values().birthday()).isEqualTo(LocalDate.of(1992, 3, 12));
        assertThat(prepared.values().gender()).isEqualTo("female");
        assertThat(prepared.values().bloodGroup()).isEqualTo("B+");
        assertThat(prepared.values().allergies()).containsExactly("none");
        assertThat(prepared.values().emergencyPhone()).isEqualTo("+919845012345");
        assertThat(ProfileRules.split(ProfileRules.join(List.of("none")))).containsExactly("none");
        assertThat(ProfileRules.split(" ")).isEmpty();
        assertThat(ProfileRules.split(null)).isEmpty();
    }

    @Test
    void blanksClearOptionalFields() {
        ObjectNode body = json.createObjectNode();
        body.put("displayName", "Priya");
        body.put("email", " ");
        body.put("birthday", " ");
        body.put("gender", " ");
        body.put("bloodGroup", " ");
        body.putNull("allergies");
        body.put("allergyNote", " ");
        body.put("emergencyName", " ");
        body.put("emergencyPhone", " ");
        ProfileRules.Prepared prepared = ProfileRules.prepare(body, today);
        assertThat(prepared.problem()).isNull();
        assertThat(prepared.values().email()).isNull();
        assertThat(prepared.values().birthday()).isNull();
        assertThat(prepared.values().gender()).isNull();
        assertThat(prepared.values().bloodGroup()).isNull();
        assertThat(prepared.values().allergies()).isEmpty();
        assertThat(prepared.values().emergencyName()).isNull();
    }

    @Test
    void eachInvalidFieldIsRejected() {
        assertThat(ProfileRules.prepare(null, today).problem()).isEqualTo("Profile details are required");
        assertThat(ProfileRules.prepare(json.createArrayNode(), today).problem())
                .isEqualTo("Profile details are required");
        ObjectNode body = json.createObjectNode();
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Full name is required");
        body.put("displayName", "P".repeat(81));
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Full name is too long");
        body.put("displayName", "Priya");
        body.put("email", "not-an-email");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Email is not valid");
        body.put("email", "a@b." + "c".repeat(160));
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Email is not valid");
        body.remove("email");
        body.put("birthday", "1992-13-01");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Date of birth is not a valid date");
        body.put("birthday", "1899-01-01");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Date of birth is not a valid date");
        body.put("birthday", "2026-11-30");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Date of birth is not a valid date");
        body.remove("birthday");
        body.put("gender", "unknown");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Choose Female, Male, or Other");
        body.put("gender", "Male");
        body.put("bloodGroup", "C+");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Choose a blood group");
        body.put("bloodGroup", "o-");
        body.put("allergies", "none");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Allergy is not recognised");
        body.putArray("allergies").add("pollen");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Allergy is not recognised");
        body.putArray("allergies").add("None").add("aspirin");
        assertThat(ProfileRules.prepare(body, today).problem())
                .isEqualTo("None known cannot be combined with another allergy");
        body.putArray("allergies").add("Penicillin").add("penicillin");
        body.put("allergyNote", "N".repeat(121));
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Any other allergy is too long");
        body.put("allergyNote", "ibuprofen");
        body.put("emergencyPhone", "9845012345");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Emergency contact name is required");
        body.put("emergencyName", "R".repeat(81));
        body.remove("emergencyPhone");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Emergency contact name is too long");
        body.put("emergencyName", "Rahul");
        body.put("emergencyPhone", "12345");
        assertThat(ProfileRules.prepare(body, today).problem()).isEqualTo("Emergency mobile number is not valid");
    }

    private ObjectNode sheet() {
        ObjectNode body = json.createObjectNode();
        body.put("displayName", " Priya Sharma ");
        body.put("email", " Priya@Example.com ");
        body.put("birthday", "1992-03-12");
        body.put("gender", "Female");
        body.put("bloodGroup", "b+");
        body.putArray("allergies").add("none");
        body.put("allergyNote", " ibuprofen ");
        body.put("emergencyName", " Rahul ");
        body.put("emergencyPhone", "98450 12345");
        return body;
    }
}
