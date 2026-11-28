package in.medmate.pharmacy_server.customer;

import com.fasterxml.jackson.databind.JsonNode;

public final class PrivacyRules {

    private PrivacyRules() {}

    public record Values(
            boolean location,
            boolean notifications,
            boolean camera,
            boolean health,
            boolean usage,
            boolean offers,
            boolean payments) {}

    public record Prepared(Values values, String problem) {}

    public static Prepared prepare(JsonNode body) {
        if (body == null || !body.isObject()) {
            return fail("Privacy settings are required");
        }
        JsonNode permissions = body.get("permissions");
        JsonNode consents = body.get("consents");
        if (permissions == null || !permissions.isObject() || consents == null || !consents.isObject()) {
            return fail("Privacy settings are required");
        }
        Boolean location = flag(permissions, "location");
        Boolean notifications = flag(permissions, "notifications");
        Boolean camera = flag(permissions, "camera");
        Boolean health = flag(consents, "health");
        Boolean usage = flag(consents, "usage");
        Boolean offers = flag(consents, "offers");
        Boolean payments = flag(consents, "payments");
        if (location == null
                || notifications == null
                || camera == null
                || health == null
                || usage == null
                || offers == null
                || payments == null) {
            return fail("Privacy settings are required");
        }
        return new Prepared(
                new Values(location, notifications, camera, health, usage, offers, payments), null);
    }

    private static Boolean flag(JsonNode body, String field) {
        if (!body.has(field) || !body.get(field).isBoolean()) {
            return null;
        }
        return body.get(field).booleanValue();
    }

    private static Prepared fail(String problem) {
        return new Prepared(null, problem);
    }
}
