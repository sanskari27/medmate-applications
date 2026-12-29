package in.medmate.pharmacy.domain.teamchat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "team_chat_member")
public class TeamChatMember {

  @Id private UUID id;

  @Column(name = "thread_id", nullable = false)
  private UUID threadId;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "joined_at", nullable = false)
  private Instant joinedAt;

  @Column(name = "last_read_at")
  private Instant lastReadAt;

  protected TeamChatMember() {}

  public static TeamChatMember join(UUID threadId, UUID accountId, Instant now) {
    TeamChatMember member = new TeamChatMember();
    member.id = UUID.randomUUID();
    member.threadId = threadId;
    member.accountId = accountId;
    member.joinedAt = now;
    return member;
  }

  public UUID getThreadId() {
    return threadId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public Instant getLastReadAt() {
    return lastReadAt;
  }

  public void read(Instant now) {
    this.lastReadAt = now;
  }
}
