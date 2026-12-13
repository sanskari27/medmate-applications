package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "review_decision")
public class ReviewDecision {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, length = 32)
  private String stage;

  @Column(nullable = false, length = 16)
  private String decision;

  @Column(length = 2000)
  private String comment;

  @Column(name = "actor_account_id", nullable = false)
  private UUID actorAccountId;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected ReviewDecision() {}

  public ReviewDecision(
      UUID id,
      UUID pharmacyId,
      String stage,
      String decision,
      String comment,
      UUID actorAccountId,
      Instant createdAt) {
    this.id = id;
    this.pharmacyId = pharmacyId;
    this.stage = stage;
    this.decision = decision;
    this.comment = comment;
    this.actorAccountId = actorAccountId;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }

  public String getStage() {
    return stage;
  }

  public String getDecision() {
    return decision;
  }

  public String getComment() {
    return comment;
  }

  public UUID getActorAccountId() {
    return actorAccountId;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
