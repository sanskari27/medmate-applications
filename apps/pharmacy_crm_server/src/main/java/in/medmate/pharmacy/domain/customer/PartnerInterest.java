package in.medmate.pharmacy.domain.customer;

import in.medmate.pharmacy.domain.customer.ProfileRules.Partner;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_partner_interest")
public class PartnerInterest {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "pharmacy_name", nullable = false, columnDefinition = "text")
  private String pharmacyName;

  @Column(nullable = false, columnDefinition = "text")
  private String area;

  @Column(nullable = false, columnDefinition = "text")
  private String phone;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected PartnerInterest() {}

  public static PartnerInterest create(UUID accountId, Partner partner, Instant createdAt) {
    PartnerInterest row = new PartnerInterest();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.pharmacyName = partner.pharmacyName();
    row.area = partner.area();
    row.phone = partner.phone();
    row.createdAt = createdAt;
    return row;
  }

  public UUID getId() {
    return id;
  }
}
