package in.medmate.pharmacy_server.customer;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.phone.PhoneNumbers;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ProfileRules {

    public static final int NAME_MAX = 80;
    public static final int NOTE_MAX = 120;

    private static final int EMAIL_MAX = 160;
    private static final LocalDate EARLIEST = LocalDate.of(1900, 1, 1);
    private static final Set<String> GENDERS = Set.of("female", "male", "other");
    private static final Set<String> BLOOD = Set.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    private static final Set<String> ALLERGIES = Set.of("penicillin", "sulfa", "aspirin", "painkillers", "none");

    private ProfileRules() {}

    public record Values(
            String displayName,
            String email,
            LocalDate birthday,
            String gender,
            String bloodGroup,
            List<String> allergies,
            String allergyNote,
            String emergencyName,
            String emergencyPhone) {}

    public record Prepared(Values values, String problem) {}

    public static Prepared prepare(JsonNode body, LocalDate today) {
        if (body == null || !body.isObject()) {
            return fail("Profile details are required");
        }
        String name = required(body, "displayName", "Full name", NAME_MAX);
        if (name == null) {
            return fail(requiredProblem(body, "displayName", "Full name", NAME_MAX));
        }
        String emailProblem = emailProblem(body);
        if (emailProblem != null) {
            return fail(emailProblem);
        }
        String birthdayProblem = birthdayProblem(body, today);
        if (birthdayProblem != null) {
            return fail(birthdayProblem);
        }
        String gender = choice(body, "gender", GENDERS);
        if (rejectedChoice(body, "gender", gender)) {
            return fail("Choose Female, Male, or Other");
        }
        String blood = choice(body, "bloodGroup", BLOOD);
        if (rejectedChoice(body, "bloodGroup", blood)) {
            return fail("Choose a blood group");
        }
        List<String> allergies = new ArrayList<>();
        String allergyProblem = allergies(body, allergies);
        if (allergyProblem != null) {
            return fail(allergyProblem);
        }
        String note = optional(body, "allergyNote", NOTE_MAX);
        if (tooLong(body, "allergyNote", NOTE_MAX)) {
            return fail("Any other allergy is too long");
        }
        String emergencyProblem = emergencyProblem(body);
        if (emergencyProblem != null) {
            return fail(emergencyProblem);
        }
        String emergencyName = blankToNull(text(body.get("emergencyName")));
        String emergencyPhone = emergencyName == null ? null : PhoneNumbers.normalize(text(body.get("emergencyPhone")));
        return new Prepared(
                new Values(
                        name,
                        email(body),
                        birthday(body),
                        gender,
                        blood,
                        List.copyOf(allergies),
                        note,
                        emergencyName,
                        emergencyPhone),
                null);
    }

    public static String join(List<String> values) {
        return String.join(",", values);
    }

    public static List<String> split(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return List.copyOf(List.of(raw.split(",")));
    }

    private static String requiredProblem(JsonNode body, String field, String label, int max) {
        if (!body.hasNonNull(field)
                || text(body.get(field)) == null
                || text(body.get(field)).isBlank()) {
            return label + " is required";
        }
        return label + " is too long";
    }

    private static String required(JsonNode body, String field, String label, int max) {
        String value = text(body.get(field));
        if (value == null || value.isBlank() || value.length() > max) {
            return null;
        }
        return value.trim();
    }

    private static String emailProblem(JsonNode body) {
        if (!present(body, "email")) {
            return null;
        }
        String value = text(body.get("email"));
        if (value == null || value.isBlank()) {
            return null;
        }
        String email = value.trim();
        if (email.length() > EMAIL_MAX || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            return "Email is not valid";
        }
        return null;
    }

    private static String email(JsonNode body) {
        if (!present(body, "email")) {
            return null;
        }
        String value = text(body.get("email"));
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static String birthdayProblem(JsonNode body, LocalDate today) {
        if (!present(body, "birthday")) {
            return null;
        }
        String value = text(body.get("birthday"));
        if (value == null || value.isBlank()) {
            return null;
        }
        LocalDate day;
        try {
            day = LocalDate.parse(value.trim());
        } catch (DateTimeParseException error) {
            return "Date of birth is not a valid date";
        }
        if (day.isBefore(EARLIEST) || day.isAfter(today)) {
            return "Date of birth is not a valid date";
        }
        return null;
    }

    private static LocalDate birthday(JsonNode body) {
        if (!present(body, "birthday")) {
            return null;
        }
        String value = text(body.get("birthday"));
        if (value == null || value.isBlank()) {
            return null;
        }
        return LocalDate.parse(value.trim());
    }

    private static String choice(JsonNode body, String field, Set<String> allowed) {
        if (!present(body, field)) {
            return null;
        }
        String value = text(body.get(field));
        if (value == null || value.isBlank()) {
            return null;
        }
        String choice = value.trim().toLowerCase(Locale.ROOT);
        if (field.equals("bloodGroup")) {
            choice = value.trim().toUpperCase(Locale.ROOT);
        }
        return allowed.contains(choice) ? choice : null;
    }

    private static String allergies(JsonNode body, List<String> target) {
        if (!body.has("allergies") || body.get("allergies").isNull()) {
            return null;
        }
        JsonNode node = body.get("allergies");
        if (!node.isArray()) {
            return "Allergy is not recognised";
        }
        for (JsonNode item : node) {
            String value = text(item);
            if (value == null || !ALLERGIES.contains(value.trim().toLowerCase(Locale.ROOT))) {
                return "Allergy is not recognised";
            }
            String allergy = value.trim().toLowerCase(Locale.ROOT);
            if (!target.contains(allergy)) {
                target.add(allergy);
            }
        }
        if (target.contains("none") && target.size() > 1) {
            return "None known cannot be combined with another allergy";
        }
        return null;
    }

    private static String emergencyProblem(JsonNode body) {
        String name = text(body.get("emergencyName"));
        String phone = text(body.get("emergencyPhone"));
        boolean named = name != null && !name.isBlank();
        boolean numbered = phone != null && !phone.isBlank();
        if (!named && !numbered) {
            return null;
        }
        if (!named || name.trim().length() > NAME_MAX) {
            return named ? "Emergency contact name is too long" : "Emergency contact name is required";
        }
        if (!numbered || PhoneNumbers.normalize(phone) == null) {
            return "Emergency mobile number is not valid";
        }
        return null;
    }

    private static String optional(JsonNode body, String field, int max) {
        if (!present(body, field)) {
            return null;
        }
        String value = text(body.get(field));
        if (value == null || value.isBlank() || value.trim().length() > max) {
            return null;
        }
        return value.trim();
    }

    private static boolean tooLong(JsonNode body, String field, int max) {
        if (!present(body, field)) {
            return false;
        }
        String value = text(body.get(field));
        return value != null && value.trim().length() > max;
    }

    private static boolean rejectedChoice(JsonNode body, String field, String parsed) {
        if (!present(body, field)) {
            return false;
        }
        String value = text(body.get(field));
        return value != null && !value.isBlank() && parsed == null;
    }

    private static boolean present(JsonNode body, String field) {
        return body.has(field) && !body.get(field).isNull();
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual() && !node.isNumber()) {
            return null;
        }
        return node.asText();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static Prepared fail(String problem) {
        return new Prepared(null, problem);
    }
}
