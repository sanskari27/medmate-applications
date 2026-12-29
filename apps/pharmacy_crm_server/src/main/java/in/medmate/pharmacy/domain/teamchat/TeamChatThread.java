package in.medmate.pharmacy.domain.teamchat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "team_chat_thread")
public class TeamChatThread {

  @Id private UUID id;

  @Column(nullable = false)
  private String kind;

  private String name;

  @Column(name = "direct_low")
  private UUID directLow;

  @Column(name = "direct_high")
  private UUID directHigh;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "last_message_at")
  private Instant lastMessageAt;

  protected TeamChatThread() {}

  public static TeamChatThread direct(UUID low, UUID high, UUID by, Instant now) {
    TeamChatThread thread = new TeamChatThread();
    thread.id = UUID.randomUUID();
    thread.kind = "direct";
    thread.directLow = low;
    thread.directHigh = high;
    thread.createdBy = by;
    thread.createdAt = now;
    return thread;
  }

  public static TeamChatThread group(String name, UUID by, Instant now) {
    TeamChatThread thread = new TeamChatThread();
    thread.id = UUID.randomUUID();
    thread.kind = "group";
    thread.name = name;
    thread.createdBy = by;
    thread.createdAt = now;
    return thread;
  }

  public UUID getId() {
    return id;
  }

  public String getKind() {
    return kind;
  }

  public String getName() {
    return name;
  }

  public UUID getDirectLow() {
    return directLow;
  }

  public UUID getDirectHigh() {
    return directHigh;
  }

  public Instant getLastMessageAt() {
    return lastMessageAt;
  }

  public void touch(Instant now) {
    this.lastMessageAt = now;
  }
}
