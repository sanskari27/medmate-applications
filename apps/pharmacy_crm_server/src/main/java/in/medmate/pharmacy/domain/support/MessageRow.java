package in.medmate.pharmacy.domain.support;

import java.time.Instant;
import java.util.UUID;

public record MessageRow(
    UUID id, UUID authorId, String body, Instant createdAt, String imageType) {}
