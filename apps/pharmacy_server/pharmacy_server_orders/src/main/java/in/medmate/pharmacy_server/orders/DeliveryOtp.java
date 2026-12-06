package in.medmate.pharmacy_server.orders;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/** Four-digit code the customer sees and the rider must enter to mark the order delivered. */
public final class DeliveryOtp {

    public static final int MAX_ATTEMPTS = 5;
    public static final String REQUIRED = "Enter the 4-digit delivery OTP";
    public static final String INCORRECT = "Delivery OTP is incorrect";
    public static final String LOCKED = "Delivery OTP is locked";

    private static final SecureRandom RANDOM = new SecureRandom();

    private DeliveryOtp() {}

    public static String issue() {
        return "%04d".formatted(RANDOM.nextInt(10_000));
    }

    public static String supplied(JsonNode body) {
        if (body == null || !body.isObject() || !body.path("otp").isTextual()) {
            return "";
        }
        return body.get("otp").asText().trim();
    }

    /** Null when the value is exactly four digits. */
    public static String problem(String supplied) {
        if (supplied == null || !supplied.matches("\\d{4}")) {
            return REQUIRED;
        }
        return null;
    }

    public static boolean matches(String stored, String supplied) {
        if (stored == null || supplied == null) {
            return false;
        }
        return MessageDigest.isEqual(
                stored.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8));
    }
}
