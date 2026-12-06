package in.medmate.pharmacy_server.support.access;

import in.medmate.pharmacy_server.identity.access.AccountType;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class SupportRules {

    public static final List<String> TICKET_CATEGORIES =
            List.of("Billing", "Inventory", "Online store", "Payments", "Account", "Other");
    public static final List<String> CUSTOMER_CATEGORIES =
            List.of("Orders", "Delivery", "Prescriptions", "Payments", "Account", "Other");
    public static final List<String> RIDER_CATEGORIES = List.of("Orders", "Payout", "Account", "Safety", "Other");
    public static final String LIVE_CHAT = "Live chat";
    public static final int SUBJECT_LIMIT = 140;
    public static final int MESSAGE_LIMIT = 4000;
    public static final int QUESTION_LIMIT = 300;
    public static final int IMAGE_LIMIT = 2_000_000;

    private SupportRules() {}

    public enum Status {
        WAITING,
        OPEN,
        RESOLVED;

        public String wire() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Status parse(String raw) {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        }
    }

    public record Opened(String subject, String category, String firstMessage) {}

    public record Phase(Status status, UUID assigneeId) {}

    public record FaqText(String question, String answer) {}

    public record Photo(String type, byte[] body) {}

    public static List<String> ticketCategories(AccountType type) {
        if (type == AccountType.CUSTOMER) {
            return CUSTOMER_CATEGORIES;
        }
        if (type == AccountType.RIDER) {
            return RIDER_CATEGORIES;
        }
        return TICKET_CATEGORIES;
    }

    public static Opened open(AccountType type, String kind, String subject, String category, String details) {
        if ("chat".equals(kind)) {
            return new Opened(subject(subject), LIVE_CHAT, null);
        }
        if (!"ticket".equals(kind)) {
            throw bad("Support case kind is not recognised.");
        }
        if (category == null || !ticketCategories(type).contains(category)) {
            throw bad("Category is not recognised.");
        }
        return new Opened(subject(subject), category, optionalText(details, "Details are too long."));
    }

    public static Phase claim(Phase phase, UUID actor) {
        if (phase.status() != Status.WAITING) {
            throw conflict("This chat has already been picked up.");
        }
        return new Phase(Status.OPEN, actor);
    }

    public static Phase reply(Phase phase) {
        if (phase.status() == Status.RESOLVED) {
            throw conflict("This chat is already resolved.");
        }
        return phase;
    }

    public static Phase resolve(Phase phase) {
        if (phase.status() == Status.RESOLVED) {
            throw conflict("This chat is already resolved.");
        }
        return new Phase(Status.RESOLVED, phase.assigneeId());
    }

    public static String message(String raw) {
        String text = required(raw, "Message is required.");
        if (text.length() > MESSAGE_LIMIT) {
            throw bad("Message is too long.");
        }
        return text;
    }

    public static String caption(String raw, boolean photo) {
        if (raw == null || raw.isBlank()) {
            if (photo) {
                return "";
            }
            throw bad("Message is required.");
        }
        return message(raw);
    }

    public static Photo photo(String contentType, byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        int split = type.indexOf(';');
        type = (split >= 0 ? type.substring(0, split) : type).trim();
        if ("image/jpg".equals(type)) {
            type = "image/jpeg";
        }
        if (!"image/jpeg".equals(type) && !"image/png".equals(type) && !"image/webp".equals(type)) {
            throw bad("Photo must be a JPEG, PNG, or WebP.");
        }
        if (body.length > IMAGE_LIMIT) {
            throw bad("Photo is too large.");
        }
        return new Photo(type, body);
    }

    public static String dataUrl(String type, byte[] body) {
        if (type == null || type.isBlank() || body == null || body.length == 0) {
            return null;
        }
        return "data:" + type + ";base64," + Base64.getEncoder().encodeToString(body);
    }

    public static FaqText faq(String question, String answer) {
        String cleanQuestion = required(question, "Question is required.");
        String cleanAnswer = required(answer, "Answer is required.");
        if (cleanQuestion.length() > QUESTION_LIMIT) {
            throw bad("Question is too long.");
        }
        if (cleanAnswer.length() > MESSAGE_LIMIT) {
            throw bad("Answer is too long.");
        }
        return new FaqText(cleanQuestion, cleanAnswer);
    }

    private static String subject(String raw) {
        String text = required(raw, "Subject is required.");
        if (text.length() > SUBJECT_LIMIT) {
            throw bad("Subject is too long.");
        }
        return text;
    }

    private static String optionalText(String raw, String tooLong) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim();
        if (text.length() > MESSAGE_LIMIT) {
            throw bad(tooLong);
        }
        return text;
    }

    private static String required(String raw, String detail) {
        if (raw == null || raw.isBlank()) {
            throw bad(detail);
        }
        return raw.trim();
    }

    private static SupportProblem bad(String detail) {
        return new SupportProblem(SupportProblem.Kind.BAD_REQUEST, detail);
    }

    private static SupportProblem conflict(String detail) {
        return new SupportProblem(SupportProblem.Kind.CONFLICT, detail);
    }
}
