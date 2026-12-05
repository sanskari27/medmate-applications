package in.medmate.pharmacy_server.shared.push;

import java.util.UUID;

/** A push to send after the surrounding transaction commits. */
public record PushNotice(
        UUID accountId, PushAudience audience, String title, String body, String type, String subjectId) {}
