package in.medmate.pharmacy.application.notifications;

import in.medmate.pharmacy.domain.notifications.Audience;
import java.util.UUID;

public record Notice(
    UUID accountId, Audience audience, String type, String title, String body, String subjectId) {}
