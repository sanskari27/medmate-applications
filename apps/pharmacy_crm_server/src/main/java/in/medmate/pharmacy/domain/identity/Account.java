package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "account")
public class Account {

  @Id private UUID id;

  @Column(nullable = false, length = 20)
  private String phone;

  @Column(name = "account_type", nullable = false, length = 20)
  private String accountType;

  @Column(name = "display_name", length = 80)
  private String displayName;

  @Column(nullable = false)
  private boolean disabled;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected Account() {}

  public Account(UUID id, String phone, String accountType, String displayName, Instant createdAt) {
    this.id = id;
    this.phone = phone;
    this.accountType = accountType;
    this.displayName = displayName;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public String getPhone() {
    return phone;
  }

  public String getAccountType() {
    return accountType;
  }

  public String getDisplayName() {
    return displayName;
  }

  public boolean isDisabled() {
    return disabled;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  /** The phone is freed, so the same person can sign up again as somebody new. */
  public void erase() {
    releasePhone();
    this.displayName = null;
    this.disabled = true;
  }

  public void releasePhone() {
    this.phone = "deleted-" + id.toString().replace("-", "").substring(0, 12);
  }

  public void setPhone(String phone) {
    this.phone = phone;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public void setDisabled(boolean disabled) {
    this.disabled = disabled;
  }
}
