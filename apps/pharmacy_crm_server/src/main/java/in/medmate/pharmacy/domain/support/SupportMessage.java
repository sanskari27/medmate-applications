package in.medmate.pharmacy.domain.support;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "support_message")
public class SupportMessage {

  @Id private UUID id;

  @Column(name = "case_id", nullable = false)
  private UUID caseId;

  @Column(name = "author_id", nullable = false)
  private UUID authorId;

  @Column(nullable = false, columnDefinition = "text")
  private String body;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "image_type", columnDefinition = "text")
  private String imageType;

  @Column(name = "image_bytes", columnDefinition = "bytea")
  private byte[] imageBytes;

  protected SupportMessage() {}

  public static SupportMessage create(
      UUID caseId,
      UUID authorId,
      String body,
      Instant createdAt,
      String imageType,
      byte[] imageBytes) {
    SupportMessage message = new SupportMessage();
    message.id = UUID.randomUUID();
    message.caseId = caseId;
    message.authorId = authorId;
    message.body = body;
    message.createdAt = createdAt;
    message.imageType = imageType;
    message.imageBytes = imageBytes;
    return message;
  }

  public UUID getId() {
    return id;
  }

  public UUID getCaseId() {
    return caseId;
  }

  public UUID getAuthorId() {
    return authorId;
  }

  public String getBody() {
    return body;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public String getImageType() {
    return imageType;
  }

  public byte[] getImageBytes() {
    return imageBytes;
  }
}
