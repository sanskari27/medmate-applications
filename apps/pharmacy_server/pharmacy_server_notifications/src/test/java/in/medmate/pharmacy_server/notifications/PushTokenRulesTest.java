package in.medmate.pharmacy_server.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

class PushTokenRulesTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void acceptsIosAndAndroid() {
        assertThat(PushTokenRules.prepare(body("a".repeat(32), "ios")).platform())
                .isEqualTo("IOS");
        assertThat(PushTokenRules.prepare(body("a".repeat(32), "android")).platform())
                .isEqualTo("ANDROID");
    }

    @Test
    void rejectsAShortOrBlankToken() {
        assertThat(PushTokenRules.prepare(body("short", "ios")).problem()).isEqualTo("Token is not valid");
        assertThat(PushTokenRules.prepare(body("token with spaces inside!!", "ios"))
                        .problem())
                .isEqualTo("Token is not valid");
        assertThat(PushTokenRules.prepare(json.createObjectNode()).problem()).isEqualTo("Token is required");
    }

    @Test
    void rejectsAnUnknownPlatform() {
        assertThat(PushTokenRules.prepare(body("a".repeat(32), "web")).problem())
                .isEqualTo("Platform is not recognised");
    }

    private ObjectNode body(String token, String platform) {
        ObjectNode body = json.createObjectNode();
        body.put("token", token);
        body.put("platform", platform);
        return body;
    }
}
