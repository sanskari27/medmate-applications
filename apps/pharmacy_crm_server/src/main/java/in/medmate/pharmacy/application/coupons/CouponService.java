package in.medmate.pharmacy.application.coupons;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.coupons.Coupon;
import in.medmate.pharmacy.domain.coupons.CouponPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponRedemption;
import in.medmate.pharmacy.domain.coupons.CouponRules;
import in.medmate.pharmacy.domain.coupons.CouponRules.Draft;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.persistence.coupons.CouponPharmacyRepository;
import in.medmate.pharmacy.persistence.coupons.CouponRedemptionRepository;
import in.medmate.pharmacy.persistence.coupons.CouponRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponService {

  private static final ObjectMapper JSON =
      new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final CouponRepository coupons;
  private final CouponPharmacyRepository links;
  private final CouponRedemptionRepository redemptions;
  private final PharmacyRepository pharmacies;
  private final DocumentStore documents;
  private final UploadSwap swap;
  private final CouponCommits commits;
  private final AppClock clock;

  public CouponService(
      CouponRepository coupons,
      CouponPharmacyRepository links,
      CouponRedemptionRepository redemptions,
      PharmacyRepository pharmacies,
      DocumentStore documents,
      UploadSwap swap,
      CouponCommits commits,
      AppClock clock) {
    this.coupons = coupons;
    this.links = links;
    this.redemptions = redemptions;
    this.pharmacies = pharmacies;
    this.documents = documents;
    this.swap = swap;
    this.commits = commits;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PlatformPage listPlatform(String page, String size) {
    platform(StaffRight.COUPONS_READ);
    CouponRules.Page query = check(() -> CouponRules.page(page, size));
    Page<Coupon> listed =
        coupons.findByOwnerPharmacyIdIsNull(
            PageRequest.of(
                query.page() - 1,
                query.size(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
    List<Summary> views = new ArrayList<>();
    for (Coupon row : listed.getContent()) {
      views.add(summary(row));
    }
    return new PlatformPage(views, query.page(), query.size(), listed.getTotalElements());
  }

  @Transactional(readOnly = true)
  public PlatformBody getPlatform(UUID id) {
    platform(StaffRight.COUPONS_READ);
    return new PlatformBody(detail(platform(id)));
  }

  public PlatformBody createPlatform(JsonNode body, BannerUpload banner) {
    platform(StaffRight.COUPONS_ACT);
    Draft draft = check(() -> CouponRules.create(fields(body, CouponRules.TITLE)));
    requirePharmacies(draft.pharmacyIds());
    return new PlatformBody(detail(saveNew(null, draft, banner).coupon()));
  }

  public PlatformBody updatePlatform(UUID id, JsonNode body, BannerUpload banner) {
    platform(StaffRight.COUPONS_ACT);
    Coupon existing = platform(id);
    Draft draft =
        check(() -> CouponRules.replace(fields(body, CouponRules.TITLE), existing.getCode()));
    requirePharmacies(draft.pharmacyIds());
    return new PlatformBody(detail(saveExisting(id, null, draft, banner).coupon()));
  }

  @Transactional(readOnly = true)
  public PharmacyList listPharmacy() {
    UUID pharmacyId = pharmacy(CouponRules.READ, CouponRules.CANNOT_READ).pharmacyId();
    List<PharmacyCoupon> views = new ArrayList<>();
    for (Coupon row : coupons.findByOwnerPharmacyIdOrderByCreatedAtDescIdDesc(pharmacyId)) {
      views.add(pharmacyView(row));
    }
    return new PharmacyList(views);
  }

  public PharmacyBody createPharmacy(JsonNode body, BannerUpload banner) {
    UUID pharmacyId = pharmacy(CouponRules.CREATE, CouponRules.CANNOT_CREATE).pharmacyId();
    Draft draft =
        check(() -> CouponRules.create(owned(fields(body, CouponRules.TITLE), pharmacyId)));
    requirePharmacies(draft.pharmacyIds());
    return new PharmacyBody(pharmacyView(saveNew(pharmacyId, draft, banner).coupon()));
  }

  public BannerFile bannerFile(UUID pharmacyId, String slot) {
    UUID couponId = CouponRules.bannerCoupon(slot);
    if (couponId == null) {
      return null;
    }
    Coupon row =
        coupons.findById(couponId).orElseThrow(() -> ApiException.notFound(CouponRules.NOT_FOUND));
    if (!filesOf(row.getOwnerPharmacyId()).equals(pharmacyId)) {
      throw ApiException.notFound(CouponRules.NOT_FOUND);
    }
    byte[] body =
        documents
            .get(row.getBannerKey())
            .orElseThrow(() -> ApiException.notFound(CouponRules.NOT_FOUND));
    return new BannerFile(body, row.getBannerContentType());
  }

  public PharmacyBody updatePharmacy(UUID id, JsonNode body, BannerUpload banner) {
    UUID pharmacyId = pharmacy(CouponRules.UPDATE, CouponRules.CANNOT_UPDATE).pharmacyId();
    Coupon existing =
        coupons
            .findByIdAndOwnerPharmacyId(id, pharmacyId)
            .orElseThrow(() -> ApiException.notFound(CouponRules.NOT_FOUND));
    Draft draft =
        check(
            () ->
                CouponRules.replace(
                    owned(fields(body, CouponRules.TITLE), pharmacyId), existing.getCode()));
    return new PharmacyBody(pharmacyView(saveExisting(id, pharmacyId, draft, banner).coupon()));
  }

  @Transactional(readOnly = true)
  public CustomerList listForCustomer(String pharmacyId) {
    customer();
    UUID id = pharmacyUuid(pharmacyId);
    if (pharmacies.findById(id).isEmpty()) {
      throw ApiException.notFound(CouponRules.PHARMACY_MISSING);
    }
    List<CustomerCoupon> views = new ArrayList<>();
    for (Coupon row : coupons.visibleAt(id, clock.instant())) {
      views.add(
          new CustomerCoupon(
              row.getId(),
              row.getCode(),
              row.getTitle(),
              row.getDiscountType(),
              CouponRules.money(row.getDiscountValue()),
              banner(row)));
    }
    return new CustomerList(views);
  }

  @Transactional(readOnly = true)
  public Preview preview(JsonNode body) {
    Principal actor = customer();
    CouponRules.PreviewRequest request =
        check(() -> CouponRules.preview(fields(body, CouponRules.CODE_REQUIRED)));
    Coupon row =
        coupons
            .findByCode(request.code())
            .orElseThrow(() -> ApiException.badRequest(CouponRules.NOT_RECOGNISED));
    CouponRules.Quote quote =
        CouponRules.quote(
            snapshot(row),
            redemptions.countByCouponId(row.getId()),
            redemptions.countByCouponIdAndCustomerId(row.getId(), actor.accountId()),
            request.orderTotal(),
            request.pharmacyId(),
            clock.instant());
    if (quote.problem() != null) {
      throw ApiException.badRequest(quote.problem());
    }
    return new Preview(
        row.getCode(),
        row.getTitle(),
        row.getDiscountType(),
        CouponRules.money(row.getDiscountValue()),
        CouponRules.money(quote.orderTotal()),
        CouponRules.money(quote.discount()),
        CouponRules.money(quote.payable()),
        banner(row));
  }

  @Transactional(readOnly = true)
  public CouponRules.Quote quote(
      UUID accountId, String code, BigDecimal orderTotal, List<UUID> pharmacyIds) {
    String normalized = check(() -> CouponRules.lookupCode(code));
    Coupon row = coupons.findByCode(normalized).orElse(null);
    if (row == null) {
      return new CouponRules.Quote(null, null, null, CouponRules.NOT_RECOGNISED);
    }
    CouponRules.Snapshot snap = snapshot(row);
    return CouponRules.quote(
        snap,
        redemptions.countByCouponId(row.getId()),
        redemptions.countByCouponIdAndCustomerId(row.getId(), accountId),
        orderTotal,
        pharmacyFor(snap, pharmacyIds),
        clock.instant());
  }

  /** True for a coupon that MedMate made, false for one of a pharmacy. */
  public boolean ofMedmate(String code) {
    return coupons.existsByCodeAndOwnerPharmacyIdIsNull(CouponRules.lookupCode(code));
  }

  @Transactional
  public Redemption redeem(UUID accountId, String code, UUID pharmacyId, String idempotencyKey) {
    String key = check(() -> CouponRules.idempotency(idempotencyKey));
    CouponRedemption existing =
        redemptions.findByCustomerIdAndIdempotencyKey(accountId, key).orElse(null);
    if (existing != null) {
      return redemption(existing);
    }
    String normalized = check(() -> CouponRules.lookupCode(code));
    Coupon coupon =
        coupons
            .lockByCode(normalized)
            .orElseThrow(() -> ApiException.badRequest(CouponRules.NOT_RECOGNISED));
    String problem =
        CouponRules.blocked(
            snapshot(coupon),
            clock.instant(),
            pharmacyId,
            redemptions.countByCouponId(coupon.getId()),
            redemptions.countByCouponIdAndCustomerId(coupon.getId(), accountId));
    if (problem != null) {
      throw ApiException.badRequest(problem);
    }
    CouponRedemption row =
        CouponRedemption.record(coupon.getId(), accountId, pharmacyId, key, clock.instant());
    try {
      redemptions.saveAndFlush(row);
    } catch (DataIntegrityViolationException exception) {
      if (CouponCommits.constraint(exception, "coupon_redemption_key")) {
        return redemptions
            .findByCustomerIdAndIdempotencyKey(accountId, key)
            .map(this::redemption)
            .orElseThrow(() -> exception);
      }
      throw exception;
    }
    return redemption(row);
  }

  public record Banner(String contentType, String url) {}

  public record BannerUpload(String contentType, byte[] body) {}

  public record Summary(
      UUID id,
      String code,
      String title,
      String discountType,
      String discountValue,
      String maxDiscount,
      String minOrder,
      Instant startsAt,
      Instant endsAt,
      Integer maxRedemptions,
      Integer maxPerCustomer,
      String pharmacyScope,
      int pharmacyCount,
      boolean active,
      int redemptions,
      Banner banner) {}

  public record Detail(
      UUID id,
      String code,
      String title,
      String discountType,
      String discountValue,
      String maxDiscount,
      String minOrder,
      Instant startsAt,
      Instant endsAt,
      Integer maxRedemptions,
      Integer maxPerCustomer,
      String pharmacyScope,
      List<UUID> pharmacyIds,
      boolean active,
      int redemptions,
      Instant createdAt,
      Instant updatedAt,
      Banner banner) {}

  public record PlatformPage(List<Summary> coupons, int page, int size, long total) {}

  public record PlatformBody(Detail coupon) {}

  public record PharmacyCoupon(
      UUID id,
      String code,
      String title,
      String discountType,
      String discountValue,
      String maxDiscount,
      String minOrder,
      Instant startsAt,
      Instant endsAt,
      Integer maxRedemptions,
      Integer maxPerCustomer,
      boolean active,
      int redemptions,
      Banner banner) {}

  public record PharmacyList(List<PharmacyCoupon> coupons) {}

  public record PharmacyBody(PharmacyCoupon coupon) {}

  public record BannerFile(byte[] body, String contentType) {}

  public record CustomerCoupon(
      UUID id,
      String code,
      String title,
      String discountType,
      String discountValue,
      Banner banner) {}

  public record CustomerList(List<CustomerCoupon> coupons) {}

  public record Preview(
      String code,
      String title,
      String discountType,
      String discountValue,
      String orderTotal,
      String discount,
      String payable,
      Banner banner) {}

  public record Redemption(
      UUID id,
      UUID couponId,
      UUID accountId,
      UUID pharmacyId,
      String orderTotal,
      String discount,
      Instant redeemedAt,
      String idempotencyKey) {}

  private CouponCommits.Saved saveNew(UUID owner, Draft draft, BannerUpload banner) {
    String type = prepare(banner, true);
    UUID id = UUID.randomUUID();
    String uploaded = documents.put(filesOf(owner), CouponRules.slot(id), banner.body(), type);
    Coupon row = Coupon.create(id, owner, draft, uploaded, type, clock.instant());
    CouponCommits.Saved saved = write(() -> commits.insert(row, draft.pharmacyIds()), uploaded);
    forget(saved.stale());
    return saved;
  }

  private CouponCommits.Saved saveExisting(UUID id, UUID owner, Draft draft, BannerUpload banner) {
    String type = prepare(banner, false);
    String uploaded = null;
    if (type != null) {
      uploaded = documents.put(filesOf(owner), CouponRules.slot(id), banner.body(), type);
    }
    String stored = uploaded;
    CouponCommits.Saved saved =
        write(
            () ->
                commits.update(
                    id, owner, draft, stored, type, draft.pharmacyIds(), clock.instant()),
            stored);
    forget(saved.stale());
    return saved;
  }

  private CouponCommits.Saved write(Supplier<CouponCommits.Saved> call, String uploaded) {
    try {
      return call.get();
    } catch (RuntimeException exception) {
      if (uploaded != null) {
        swap.deletePrevious(List.of(uploaded));
      }
      throw exception;
    }
  }

  private void forget(String key) {
    if (key != null) {
      swap.deletePrevious(List.of(key));
    }
  }

  private Summary summary(Coupon row) {
    return new Summary(
        row.getId(),
        row.getCode(),
        row.getTitle(),
        row.getDiscountType(),
        CouponRules.money(row.getDiscountValue()),
        CouponRules.money(row.getMaxDiscount()),
        CouponRules.money(row.getMinOrder()),
        row.getStartsAt(),
        row.getEndsAt(),
        row.getMaxRedemptions(),
        row.getMaxPerCustomer(),
        row.getPharmacyScope(),
        (int) links.countByCouponId(row.getId()),
        row.isActive(),
        (int) redemptions.countByCouponId(row.getId()),
        banner(row));
  }

  private Detail detail(Coupon row) {
    return new Detail(
        row.getId(),
        row.getCode(),
        row.getTitle(),
        row.getDiscountType(),
        CouponRules.money(row.getDiscountValue()),
        CouponRules.money(row.getMaxDiscount()),
        CouponRules.money(row.getMinOrder()),
        row.getStartsAt(),
        row.getEndsAt(),
        row.getMaxRedemptions(),
        row.getMaxPerCustomer(),
        row.getPharmacyScope(),
        pharmacyIds(row),
        row.isActive(),
        (int) redemptions.countByCouponId(row.getId()),
        row.getCreatedAt(),
        row.getUpdatedAt(),
        banner(row));
  }

  private PharmacyCoupon pharmacyView(Coupon row) {
    return new PharmacyCoupon(
        row.getId(),
        row.getCode(),
        row.getTitle(),
        row.getDiscountType(),
        CouponRules.money(row.getDiscountValue()),
        CouponRules.money(row.getMaxDiscount()),
        CouponRules.money(row.getMinOrder()),
        row.getStartsAt(),
        row.getEndsAt(),
        row.getMaxRedemptions(),
        row.getMaxPerCustomer(),
        row.isActive(),
        (int) redemptions.countByCouponId(row.getId()),
        banner(row));
  }

  private Redemption redemption(CouponRedemption row) {
    return new Redemption(
        row.getId(),
        row.getCouponId(),
        row.getCustomerId(),
        row.getPharmacyId(),
        CouponRules.money(row.getOrderTotal()),
        CouponRules.money(row.getDiscount()),
        row.getRedeemedAt(),
        row.getIdempotencyKey());
  }

  private static UUID pharmacyFor(CouponRules.Snapshot snap, List<UUID> pharmacyIds) {
    if (!"selected".equals(snap.pharmacyScope())) {
      return null;
    }
    if (pharmacyIds == null || pharmacyIds.isEmpty()) {
      return null;
    }
    for (UUID id : pharmacyIds) {
      if (!snap.pharmacyIds().contains(id)) {
        return id;
      }
    }
    return pharmacyIds.getFirst();
  }

  private CouponRules.Snapshot snapshot(Coupon row) {
    return new CouponRules.Snapshot(
        row.getDiscountType(),
        row.getDiscountValue(),
        row.getMaxDiscount(),
        row.getMinOrder(),
        row.getStartsAt(),
        row.getEndsAt(),
        row.getMaxRedemptions(),
        row.getMaxPerCustomer(),
        row.getPharmacyScope(),
        row.isActive(),
        pharmacyIds(row));
  }

  private List<UUID> pharmacyIds(Coupon row) {
    if (!"selected".equals(row.getPharmacyScope())) {
      return List.of();
    }
    List<UUID> ids = new ArrayList<>();
    for (CouponPharmacy link : links.findByCouponId(row.getId())) {
      ids.add(link.getPharmacyId());
    }
    return ids;
  }

  private Banner banner(Coupon row) {
    return new Banner(
        row.getBannerContentType(),
        "/pharmacies/"
            + filesOf(row.getOwnerPharmacyId())
            + "/documents/"
            + CouponRules.slot(row.getId()));
  }

  private Coupon platform(UUID id) {
    return coupons
        .findByIdAndOwnerPharmacyIdIsNull(id)
        .orElseThrow(() -> ApiException.notFound(CouponRules.NOT_FOUND));
  }

  private void requirePharmacies(List<UUID> ids) {
    if (ids.isEmpty()) {
      return;
    }
    if (pharmacies.countByIdIn(ids) != ids.size()) {
      throw ApiException.badRequest(CouponRules.PHARMACY_MISSING);
    }
  }

  private String prepare(BannerUpload banner, boolean required) {
    return check(() -> CouponRules.banner(contentType(banner), bytes(banner), required));
  }

  private static UUID filesOf(UUID owner) {
    if (owner == null) {
      return CouponRules.PLATFORM_FILES;
    }
    return owner;
  }

  private static void platform(StaffRight right) {
    if (!right.allows(CurrentPrincipal.require())) {
      throw ApiException.forbidden(CouponRules.DENIED);
    }
  }

  private Principal pharmacy(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor;
  }

  private Principal customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CouponRules.customer(actor)) {
      throw ApiException.forbidden(CouponRules.DENIED);
    }
    return actor;
  }

  private static UUID pharmacyUuid(String raw) {
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException exception) {
      throw ApiException.notFound(CouponRules.PHARMACY_MISSING);
    }
  }

  private static Map<String, Object> owned(Map<String, Object> fields, UUID pharmacyId) {
    Map<String, Object> copy = new HashMap<>(fields);
    copy.put("pharmacyScope", "selected");
    copy.put("pharmacyIds", List.of(pharmacyId.toString()));
    return copy;
  }

  private static Map<String, Object> fields(JsonNode body, String empty) {
    if (body == null || body.isNull() || !body.isObject()) {
      throw ApiException.badRequest(empty);
    }
    Map<String, Object> values = new HashMap<>(JSON.convertValue(body, MAP));
    number(body, values, "discountValue");
    number(body, values, "maxDiscount");
    number(body, values, "minOrder");
    number(body, values, "orderTotal");
    whole(body, values, "maxRedemptions");
    whole(body, values, "maxPerCustomer");
    return values;
  }

  private static void number(JsonNode body, Map<String, Object> values, String key) {
    JsonNode node = body.get(key);
    if (node != null && node.isNumber()) {
      values.put(key, node.decimalValue().toPlainString());
    }
  }

  private static void whole(JsonNode body, Map<String, Object> values, String key) {
    JsonNode node = body.get(key);
    if (node != null && node.isNumber()) {
      if (node.isIntegralNumber()) {
        values.put(key, node.bigIntegerValue().toString());
      } else {
        values.put(key, node.decimalValue().toPlainString());
      }
    }
  }

  private static String contentType(BannerUpload banner) {
    if (banner == null) {
      return null;
    }
    return banner.contentType();
  }

  private static byte[] bytes(BannerUpload banner) {
    if (banner == null) {
      return null;
    }
    return banner.body();
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (CouponRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
