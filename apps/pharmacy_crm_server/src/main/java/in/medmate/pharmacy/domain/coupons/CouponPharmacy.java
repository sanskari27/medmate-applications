package in.medmate.pharmacy.domain.coupons;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "coupon_pharmacy")
@IdClass(CouponPharmacy.Key.class)
public class CouponPharmacy {

  public static final class Key implements Serializable {

    public UUID couponId;

    public UUID pharmacyId;

    public Key() {}

    public Key(UUID couponId, UUID pharmacyId) {
      this.couponId = couponId;
      this.pharmacyId = pharmacyId;
    }

    @Override
    public boolean equals(Object other) {
      if (this == other) {
        return true;
      }
      if (!(other instanceof Key key)) {
        return false;
      }
      return Objects.equals(couponId, key.couponId) && Objects.equals(pharmacyId, key.pharmacyId);
    }

    @Override
    public int hashCode() {
      return Objects.hash(couponId, pharmacyId);
    }
  }

  @Id
  @Column(name = "coupon_id", nullable = false)
  private UUID couponId;

  @Id
  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  protected CouponPharmacy() {}

  public static CouponPharmacy link(UUID couponId, UUID pharmacyId) {
    CouponPharmacy row = new CouponPharmacy();
    row.couponId = couponId;
    row.pharmacyId = pharmacyId;
    return row;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
  }
}
