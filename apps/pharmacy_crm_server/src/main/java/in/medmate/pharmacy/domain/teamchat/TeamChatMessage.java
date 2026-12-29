package in.medmate.pharmacy.domain.teamchat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "team_chat_message")
public class TeamChatMessage {

  @Id private UUID id;

  @Column(name = "thread_id", nullable = false)
  private UUID threadId;

  @Column(name = "author_id", nullable = false)
  private UUID authorId;

  @Column(nullable = false, columnDefinition = "text")
  private String body;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "edited_at")
  private Instant editedAt;

  @Column(name = "deleted_at")
  private Instant deletedAt;

  @Column(name = "file_name", columnDefinition = "text")
  private String fileName;

  @Column(name = "file_type", columnDefinition = "text")
  private String fileType;

  @Column(name = "file_bytes", columnDefinition = "bytea")
  private byte[] fileBytes;

  protected TeamChatMessage() {}

  public static TeamChatMessage create(
      UUID threadId,
      UUID authorId,
      String body,
      Instant now,
      String fileName,
      String fileType,
      byte[] fileBytes) {
    TeamChatMessage message = new TeamChatMessage();
    message.id = UUID.randomUUID();
    message.threadId = threadId;
    message.authorId = authorId;
    message.body = body;
    message.createdAt = now;
    message.fileName = fileName;
    message.fileType = fileType;
    message.fileBytes = fileBytes;
    return message;
  }

  public UUID getId() {
    return id;
  }

  public UUID getThreadId() {
    return threadId;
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

  public Instant getEditedAt() {
    return editedAt;
  }

  public Instant getDeletedAt() {
    return deletedAt;
  }

  public String getFileName() {
    return fileName;
  }

  public String getFileType() {
    return fileType;
  }

  public byte[] getFileBytes() {
    return fileBytes;
  }

  public boolean deleted() {
    return deletedAt != null;
  }

  public void edit(String body, Instant now) {
    this.body = body;
    this.editedAt = now;
  }

  public void delete(Instant now) {
    this.deletedAt = now;
    this.body = "";
    this.fileName = null;
    this.fileType = null;
    this.fileBytes = null;
  }
}
