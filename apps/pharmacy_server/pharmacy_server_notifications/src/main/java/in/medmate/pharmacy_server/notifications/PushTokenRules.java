package in.medmate.pharmacy_server.notifications;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;

public final class PushTokenRules {

    private PushTokenRules() {}

    public record Prepared(String token, String platform, String problem) {
        public static Prepared problem(String detail) {
            return new Prepared(null, null, detail);
        }
    }

    public static Prepared prepare(JsonNode body) {
        if (body == null || !body.isObject()) {
            return Prepared.problem("Token is required");
        }
        if (!body.path("token").isTextual()) {
            return Prepared.problem("Token is required");
        }
        String token = body.get("token").asText().trim();
        if (token.length() < 20 || token.length() > 4096 || hasWhitespace(token)) {
            return Prepared.problem("Token is not valid");
        }
        if (!body.path("platform").isTextual()) {
            return Prepared.problem("Platform is required");
        }
        String platform = body.get("platform").asText().trim().toUpperCase(Locale.ROOT);
        if (!"IOS".equals(platform) && !"ANDROID".equals(platform)) {
            return Prepared.problem("Platform is not recognised");
        }
        return new Prepared(token, platform, null);
    }

    private static boolean hasWhitespace(String token) {
        for (int index = 0; index < token.length(); index++) {
            if (Character.isWhitespace(token.charAt(index))) {
                return true;
            }
        }
        return false;
    }
}
