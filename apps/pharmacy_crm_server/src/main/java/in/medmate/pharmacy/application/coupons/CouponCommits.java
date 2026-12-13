package in.medmate.pharmacy.application.coupons;

import in.medmate.pharmacy.domain.coupons.Coupon;
import in.medmate.pharmacy.domain.coupons.CouponPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponRules;
import in.medmate.pharmacy.domain.coupons.CouponRules.Draft;
import in.medmate.pharmacy.persistence.coupons.CouponPharmacyRepository;
import in.medmate.pharmacy.persistence.coupons.CouponRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponCommits {

  private final CouponRepository coupons;
  private final CouponPharmacyRepository links;

  public CouponCommits(CouponRepository coupons, CouponPharmacyRepository links) {
    this.coupons = coupons;
    this.links = links;
  }

  public record Saved(Coupon coupon, String stale) {}

  @Transactional
  public Saved insert(Coupon row, List<UUID> pharmacyIds) {
    flush(row, pharmacyIds);
    return new Saved(row, null);
  }

  @Transactional
  public Saved update(
      UUID id,
      UUID owner,
      Draft draft,
      String bannerKey,
      String bannerType,
      List<UUID> pharmacyIds,
      Instant now) {
    Coupon row = load(id, owner);
    String previous = row.getBannerKey();
    row.replace(draft, bannerKey, bannerType, now);
    flush(row, pharmacyIds);
    String stale = bannerKey != null && !bannerKey.equals(previous) ? previous : null;
    return new Saved(row, stale);
  }

  private Coupon load(UUID id, UUID owner) {
    if (owner == null) {
      return coupons
          .findByIdAndOwnerPharmacyIdIsNull(id)
          .orElseThrow(() -> ApiException.notFound(CouponRules.NOT_FOUND));
    }
    return coupons
        .findByIdAndOwnerPharmacyId(id, owner)
        .orElseThrow(() -> ApiException.notFound(CouponRules.NOT_FOUND));
  }

  private void flush(Coupon row, List<UUID> pharmacyIds) {
    try {
      coupons.saveAndFlush(row);
      links.deleteAll(links.findByCouponId(row.getId()));
      links.flush();
      for (UUID pharmacyId : pharmacyIds) {
        links.save(CouponPharmacy.link(row.getId(), pharmacyId));
      }
    } catch (DataIntegrityViolationException exception) {
      if (constraint(exception, "coupon_code_key")) {
        throw ApiException.badRequest(CouponRules.CODE_TAKEN);
      }
      throw exception;
    }
  }

  static boolean constraint(Throwable exception, String name) {
    for (Throwable current = exception; current != null; current = current.getCause()) {
      String message = current.getMessage();
      if (message != null && message.contains(name)) {
        return true;
      }
    }
    return false;
  }
}
