package in.medmate.pharmacy.domain.approvals;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** A reference of a bank stands for one transfer, whoever it was for. */
@Entity
@Immutable
@Table(name = "used_reference")
public class UsedReference {

  public static final String PHARMACY_PAYMENT = "pharmacy_payment";
  public static final String RIDER_CASHOUT = "rider_cashout";
  public static final String RIDER_CASH = "rider_cash";

  @Id
  @Column(name = "reference_key", columnDefinition = "text")
  private String key;

  @Column(name = "used_for", columnDefinition = "text")
  private String usedFor;

  @Column(name = "used_id")
  private UUID usedId;

  protected UsedReference() {}
}
