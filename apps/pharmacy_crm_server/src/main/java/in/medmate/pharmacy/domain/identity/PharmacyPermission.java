package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "pharmacy_permission")
public class PharmacyPermission {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "permission_key", nullable = false, length = 64)
  private String permissionKey;

  protected PharmacyPermission() {}

  public PharmacyPermission(UUID id, UUID accountId, String permissionKey) {
    this.id = id;
    this.accountId = accountId;
    this.permissionKey = permissionKey;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getPermissionKey() {
    return permissionKey;
  }
}
