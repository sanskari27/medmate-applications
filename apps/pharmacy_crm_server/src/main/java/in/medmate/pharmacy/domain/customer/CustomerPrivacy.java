package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.customer.ProfileRules.Privacy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_privacy")
public class CustomerPrivacy {

  @Id
  @Column(name = "account_id")
  private UUID accountId;

  @Column(nullable = false)
  private boolean location;

  @Column(nullable = false)
  private boolean notifications;

  @Column(nullable = false)
  private boolean camera;

  @Column(nullable = false)
  private boolean health;

  @Column(nullable = false)
  private boolean usage;

  @Column(nullable = false)
  private boolean offers;

  @Column(nullable = false)
  private boolean payments;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected CustomerPrivacy() {}

  public static CustomerPrivacy create(UUID accountId, Privacy privacy, Instant updatedAt) {
    CustomerPrivacy row = new CustomerPrivacy();
    row.accountId = accountId;
    row.apply(privacy, updatedAt);
    return row;
  }

  public void apply(Privacy privacy, Instant updatedAt) {
    this.location = privacy.location();
    this.notifications = privacy.notifications();
    this.camera = privacy.camera();
    this.health = privacy.health();
    this.usage = privacy.usage();
    this.offers = privacy.offers();
    this.payments = privacy.payments();
    this.updatedAt = updatedAt;
  }

  public boolean isLocation() {
    return location;
  }

  public boolean isNotifications() {
    return notifications;
  }

  public boolean isCamera() {
    return camera;
  }

  public boolean isHealth() {
    return health;
  }

  public boolean isUsage() {
    return usage;
  }

  public boolean isOffers() {
    return offers;
  }

  public boolean isPayments() {
    return payments;
  }
}
