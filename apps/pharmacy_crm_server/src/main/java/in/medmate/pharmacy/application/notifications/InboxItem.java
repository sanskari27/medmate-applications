package in.medmate.pharmacy.application.notifications;

import java.time.Instant;
import java.util.UUID;

public record InboxItem(
    UUID id,
    UUID pharmacyId,
    String type,
    String title,
    String body,
    String subjectId,
    String href,
    Instant createdAt) {}
