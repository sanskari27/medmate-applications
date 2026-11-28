package in.medmate.pharmacy_server.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

class PrivacyRulesTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void everyFlagIsStored() {
        PrivacyRules.Prepared prepared = PrivacyRules.prepare(settings(true));
        assertThat(prepared.problem()).isNull();
        assertThat(prepared.values().location()).isTrue();
        assertThat(prepared.values().notifications()).isFalse();
        assertThat(prepared.values().camera()).isTrue();
        assertThat(prepared.values().health()).isTrue();
        assertThat(prepared.values().usage()).isFalse();
        assertThat(prepared.values().offers()).isTrue();
        assertThat(prepared.values().payments()).isFalse();
    }

    @Test
    void aBodyWithoutBooleanFlagsIsRejected() {
        assertThat(PrivacyRules.prepare(null).problem()).isEqualTo("Privacy settings are required");
        assertThat(PrivacyRules.prepare(json.createArrayNode()).problem()).isEqualTo("Privacy settings are required");
        assertThat(PrivacyRules.prepare(json.createObjectNode()).problem()).isEqualTo("Privacy settings are required");
        ObjectNode body = json.createObjectNode();
        body.putArray("permissions");
        body.set("consents", json.createObjectNode());
        assertThat(PrivacyRules.prepare(body).problem()).isEqualTo("Privacy settings are required");
        body.set("permissions", json.createObjectNode());
        body.put("consents", "yes");
        assertThat(PrivacyRules.prepare(body).problem()).isEqualTo("Privacy settings are required");
        ObjectNode partial = settings(false);
        partial.with("consents").put("offers", "yes");
        assertThat(PrivacyRules.prepare(partial).problem()).isEqualTo("Privacy settings are required");
        ObjectNode missing = settings(false);
        missing.with("permissions").remove("camera");
        assertThat(PrivacyRules.prepare(missing).problem()).isEqualTo("Privacy settings are required");
    }

    private ObjectNode settings(boolean offers) {
        ObjectNode body = json.createObjectNode();
        ObjectNode permissions = body.putObject("permissions");
        permissions.put("location", true);
        permissions.put("notifications", false);
        permissions.put("camera", true);
        ObjectNode consents = body.putObject("consents");
        consents.put("health", true);
        consents.put("usage", false);
        consents.put("offers", offers);
        consents.put("payments", false);
        return body;
    }
}
