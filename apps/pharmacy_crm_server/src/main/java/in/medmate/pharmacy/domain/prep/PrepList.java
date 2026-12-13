package in.medmate.pharmacy.domain.prep;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "prep_list")
public class PrepList {

  @Id private UUID id;

  @Column(name = "owner_account_id", nullable = false)
  private UUID ownerAccountId;

  @Column(nullable = false, columnDefinition = "text")
  private String name;

  @Column(name = "name_key", nullable = false, columnDefinition = "text")
  private String nameKey;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected PrepList() {}

  public static PrepList create(UUID ownerId, String name, Instant now) {
    PrepList row = new PrepList();
    row.id = UUID.randomUUID();
    row.ownerAccountId = ownerId;
    row.name = name;
    row.nameKey = PrepRules.nameKey(name);
    row.createdAt = now;
    row.updatedAt = now;
    return row;
  }

  public void rename(String name, Instant now) {
    this.name = name;
    this.nameKey = PrepRules.nameKey(name);
    this.updatedAt = now;
  }

  public void touch(Instant now) {
    this.updatedAt = now;
  }

  public UUID getId() {
    return id;
  }

  public UUID getOwnerAccountId() {
    return ownerAccountId;
  }

  public String getName() {
    return name;
  }

  public String getNameKey() {
    return nameKey;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
