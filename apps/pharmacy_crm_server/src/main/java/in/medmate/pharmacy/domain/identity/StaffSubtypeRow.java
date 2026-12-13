package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "staff_subtype")
public class StaffSubtypeRow {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false, length = 32)
  private String subtype;

  protected StaffSubtypeRow() {}

  public StaffSubtypeRow(UUID id, UUID accountId, String subtype) {
    this.id = id;
    this.accountId = accountId;
    this.subtype = subtype;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getSubtype() {
    return subtype;
  }
}
