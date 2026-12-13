package in.medmate.pharmacy.domain.notifications;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "device_push_token")
public class DevicePushToken {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false)
  private String audience;

  @Column(nullable = false)
  private String platform;

  @Column(nullable = false)
  private String token;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected DevicePushToken() {}

  public static DevicePushToken create(
      UUID accountId, String audience, String platform, String token, Instant updatedAt) {
    DevicePushToken row = new DevicePushToken();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.audience = audience;
    row.platform = platform;
    row.token = token;
    row.updatedAt = updatedAt;
    return row;
  }

  public void replace(String audience, String token, Instant updatedAt) {
    this.audience = audience;
    this.token = token;
    this.updatedAt = updatedAt;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getAudience() {
    return audience;
  }

  public String getPlatform() {
    return platform;
  }

  public String getToken() {
    return token;
  }
}
