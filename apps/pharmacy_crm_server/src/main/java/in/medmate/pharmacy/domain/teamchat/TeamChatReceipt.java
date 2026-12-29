package in.medmate.pharmacy.domain.teamchat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "team_chat_receipt")
public class TeamChatReceipt {

  @Id private UUID id;

  @Column(name = "message_id", nullable = false)
  private UUID messageId;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "read_at", nullable = false)
  private Instant readAt;

  protected TeamChatReceipt() {}

  public static TeamChatReceipt of(UUID messageId, UUID accountId, Instant now) {
    TeamChatReceipt receipt = new TeamChatReceipt();
    receipt.id = UUID.randomUUID();
    receipt.messageId = messageId;
    receipt.accountId = accountId;
    receipt.readAt = now;
    return receipt;
  }

  public UUID getMessageId() {
    return messageId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public Instant getReadAt() {
    return readAt;
  }
}
