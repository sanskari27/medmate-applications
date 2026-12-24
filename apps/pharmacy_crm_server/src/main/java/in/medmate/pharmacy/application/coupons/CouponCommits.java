package in.medmate.pharmacy.application.coupons;

import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.coupons.Coupon;
import in.medmate.pharmacy.domain.coupons.CouponPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponRules;
import in.medmate.pharmacy.domain.coupons.CouponRules.Draft;
import in.medmate.pharmacy.persistence.coupons.CouponPharmacyRepository;
import in.medmate.pharmacy.persistence.coupons.CouponRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponCommits {

  private final CouponRepository coupons;
  private final CouponPharmacyRepository links;
  private final StaffAudit audit;

  public CouponCommits(CouponRepository coupons, CouponPharmacyRepository links, StaffAudit audit) {
    this.coupons = coupons;
    this.links = links;
    this.audit = audit;
  }

  public record Saved(Coupon coupon, String stale) {}

  @Transactional
  public Saved insert(Coupon row, List<UUID> pharmacyIds) {
    flush(row, pharmacyIds);
    audit.write(
        AuditEntry.of("coupon.change", "coupon", row.getId())
            .change(Map.of(), fields(row, pharmacyIds)));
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
    boolean wasActive = row.isActive();
    Map<String, Object> before =
        fields(row, links.findByCouponId(id).stream().map(CouponPharmacy::getPharmacyId).toList());
    row.replace(draft, bannerKey, bannerType, now);
    flush(row, pharmacyIds);
    audit.write(
        AuditEntry.of(wasActive && !row.isActive() ? "coupon.stop" : "coupon.change", "coupon", id)
            .change(before, fields(row, pharmacyIds)));
    String stale = bannerKey != null && !bannerKey.equals(previous) ? previous : null;
    return new Saved(row, stale);
  }

  private static Map<String, Object> fields(Coupon row, List<UUID> pharmacyIds) {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("couponCode", row.getCode());
    fields.put("title", row.getTitle());
    fields.put("discountType", row.getDiscountType());
    fields.put("discountValue", row.getDiscountValue());
    fields.put("maxDiscount", row.getMaxDiscount());
    fields.put("minOrder", row.getMinOrder());
    fields.put("startsAt", row.getStartsAt());
    fields.put("endsAt", row.getEndsAt());
    fields.put("maxRedemptions", row.getMaxRedemptions());
    fields.put("maxPerCustomer", row.getMaxPerCustomer());
    fields.put("pharmacyScope", row.getPharmacyScope());
    fields.put("pharmacyIds", pharmacyIds.stream().map(UUID::toString).sorted().toList());
    fields.put("active", row.isActive());
    fields.put("banner", row.getBannerKey());
    return fields;
  }

  private Coupon load(UUID id, UUID owner) {
    return coupons
        .lockById(id)
        .filter(row -> Objects.equals(owner, row.getOwnerPharmacyId()))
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
