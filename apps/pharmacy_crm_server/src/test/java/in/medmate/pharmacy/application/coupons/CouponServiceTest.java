package in.medmate.pharmacy.application.coupons;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.coupons.CouponService.BannerUpload;
import in.medmate.pharmacy.application.coupons.CouponService.Preview;
import in.medmate.pharmacy.application.coupons.CouponService.Redemption;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.coupons.Coupon;
import in.medmate.pharmacy.domain.coupons.CouponPharmacy;
import in.medmate.pharmacy.domain.coupons.CouponRedemption;
import in.medmate.pharmacy.domain.coupons.CouponRules;
import in.medmate.pharmacy.domain.coupons.CouponRules.Draft;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.coupons.CouponPharmacyRepository;
import in.medmate.pharmacy.persistence.coupons.CouponRedemptionRepository;
import in.medmate.pharmacy.persistence.coupons.CouponRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

class CouponServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private final CouponRepository coupons = mock(CouponRepository.class);
  private final CouponPharmacyRepository links = mock(CouponPharmacyRepository.class);
  private final CouponRedemptionRepository redemptions = mock(CouponRedemptionRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final DocumentStore documents = mock(DocumentStore.class);
  private final UploadSwap swap = new UploadSwap(documents);
  private final CouponCommits commits = new CouponCommits(coupons, links, audit);
  private final AppClock clock =
      new AppClock(Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), ZoneId.of("Asia/Kolkata")));
  private final CouponService service =
      new CouponService(coupons, links, redemptions, pharmacies, documents, swap, commits, clock);
  private final ObjectMapper json = new ObjectMapper();
  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();

  @BeforeEach
  void stubs() {
    lenient().when(coupons.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    lenient().when(documents.put(any(), any(), any(), any())).thenReturn("object-1");
    lenient().when(documents.url(any())).thenAnswer(invocation -> invocation.getArgument(0));
    lenient()
        .when(pharmacies.countByIdIn(any()))
        .thenAnswer(
            invocation -> {
              Collection<?> ids = invocation.getArgument(0);
              if (ids == null) {
                return 0L;
              }
              return (long) ids.size();
            });
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void platformListAndRead() throws Exception {
    assertThatThrownBy(() -> service.listPlatform(null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage("Sign in to continue.");
    signIn(AccountKind.PLATFORM_STAFF, null, List.of(), List.of("compliance"));
    assertThatThrownBy(() -> service.listPlatform(null, null)).hasMessage(CouponRules.DENIED);
    // Finance and support read a coupon, and only sales and an admin change it.
    signIn(AccountKind.PLATFORM_STAFF, null, List.of(), List.of("finance"));
    assertThatThrownBy(() -> service.listPlatform("0", "25")).hasMessage(CouponRules.PAGE);
    assertThatThrownBy(() -> service.createPlatform(null, null)).hasMessage(CouponRules.DENIED);
    assertThatThrownBy(() -> service.updatePlatform(UUID.randomUUID(), null, null))
        .hasMessage(CouponRules.DENIED);
    signIn(AccountKind.ADMIN, null, List.of(), List.of());
    CurrentPrincipal.set(
        new Principal(
            accountId, AccountKind.ADMIN, pharmacyId, true, false, null, List.of(), List.of()));
    assertThatThrownBy(() -> service.getPlatform(UUID.randomUUID())).hasMessage(CouponRules.DENIED);

    signIn(AccountKind.PLATFORM_STAFF, null, List.of(), List.of("sales"));
    assertThatThrownBy(() -> service.listPlatform("0", "25")).hasMessage(CouponRules.PAGE);
    Coupon plain = stored("all", null, true, null);
    when(coupons.findByOwnerPharmacyIdIsNull(any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 25), 4));
    assertThat(service.listPlatform("2", "25").coupons()).isEmpty();
    assertThat(service.listPlatform("2", "25").total()).isEqualTo(4);
    when(coupons.findByOwnerPharmacyIdIsNull(any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(plain), PageRequest.of(0, 25), 1));
    when(links.countByCouponId(plain.getId())).thenReturn(2L);
    when(redemptions.countByCouponId(plain.getId())).thenReturn(3L);
    var listed = service.listPlatform(null, null);
    assertThat(listed.coupons()).hasSize(1);
    assertThat(listed.coupons().get(0).pharmacyCount()).isEqualTo(2);
    assertThat(listed.coupons().get(0).redemptions()).isEqualTo(3);
    assertThat(listed.coupons().get(0).banner().url())
        .isEqualTo(
            "/pharmacies/"
                + CouponRules.PLATFORM_FILES
                + "/documents/"
                + CouponRules.slot(plain.getId()));
    assertThat(plain.getOwnerPharmacyId()).isNull();
    when(coupons.findById(plain.getId())).thenReturn(Optional.of(plain));
    when(documents.get("old-key")).thenReturn(Optional.of(new byte[] {4}));
    assertThat(
            service.bannerFile(CouponRules.PLATFORM_FILES, CouponRules.slot(plain.getId())).body())
        .containsExactly(4);
    assertThat(service.bannerFile(CouponRules.PLATFORM_FILES, "logo")).isNull();
    assertThatThrownBy(() -> service.bannerFile(pharmacyId, CouponRules.slot(plain.getId())))
        .hasMessage(CouponRules.NOT_FOUND);
    when(documents.get("old-key")).thenReturn(Optional.empty());
    assertThatThrownBy(
            () -> service.bannerFile(CouponRules.PLATFORM_FILES, CouponRules.slot(plain.getId())))
        .hasMessage(CouponRules.NOT_FOUND);
    UUID missing = UUID.randomUUID();
    when(coupons.findById(missing)).thenReturn(Optional.empty());
    assertThatThrownBy(
            () -> service.bannerFile(CouponRules.PLATFORM_FILES, CouponRules.slot(missing)))
        .hasMessage(CouponRules.NOT_FOUND);
    assertThat(listed.page()).isEqualTo(1);

    when(coupons.findByIdAndOwnerPharmacyIdIsNull(plain.getId())).thenReturn(Optional.of(plain));
    assertThat(service.getPlatform(plain.getId()).coupon().pharmacyIds()).isEmpty();
    assertThat(service.getPlatform(plain.getId()).coupon().code()).isEqualTo("WELCOME10");
    Coupon selected = stored("selected", null, true, null);
    when(coupons.findByIdAndOwnerPharmacyIdIsNull(selected.getId()))
        .thenReturn(Optional.of(selected));
    when(links.findByCouponId(selected.getId()))
        .thenReturn(List.of(CouponPharmacy.link(selected.getId(), pharmacyId)));
    assertThat(service.getPlatform(selected.getId()).coupon().pharmacyIds())
        .containsExactly(pharmacyId);
    assertThatThrownBy(() -> service.getPlatform(UUID.randomUUID()))
        .hasMessage(CouponRules.NOT_FOUND);
  }

  @Test
  void platformCreateWritesTheBannerAndDeletesItWhenTheCodeIsTaken() throws Exception {
    signIn(AccountKind.ADMIN, null, List.of(), List.of());
    assertThatThrownBy(() -> service.createPlatform(null, null)).hasMessage(CouponRules.TITLE);
    assertThatThrownBy(() -> service.createPlatform(NullNode.getInstance(), null))
        .hasMessage(CouponRules.TITLE);
    assertThatThrownBy(() -> service.createPlatform(json.readTree("[1]"), null))
        .hasMessage(CouponRules.TITLE);
    assertThatThrownBy(() -> service.createPlatform(json.readTree("\"x\""), null))
        .hasMessage(CouponRules.TITLE);
    assertThatThrownBy(
            () ->
                service.createPlatform(
                    json.readTree(
                        "{\"code\":\"welcome10\",\"title\":\"Welcome\",\"discountType\":\"pct\",\"discountValue\":10,\"maxDiscount\":5.5,\"maxRedemptions\":2,\"maxPerCustomer\":1.5}"),
                    png()))
        .hasMessage(CouponRules.EACH);
    verify(documents, never()).put(any(), any(), any(), any());

    var created =
        service.createPlatform(
            json.readTree(
                "{\"code\":\"welcome10\",\"title\":\"Welcome offer\",\"discountType\":\"pct\",\"discountValue\":\"10.00\",\"maxRedemptions\":\"2\"}"),
            jpg());
    assertThat(created.coupon().code()).isEqualTo("WELCOME10");
    assertThat(created.coupon().discountValue()).isEqualTo("10.00");
    assertThat(created.coupon().banner().contentType()).isEqualTo("image/jpeg");
    assertThat(created.coupon().banner().url())
        .isEqualTo(
            "/pharmacies/"
                + CouponRules.PLATFORM_FILES
                + "/documents/"
                + CouponRules.slot(created.coupon().id()));
    verify(pharmacies, never()).countByIdIn(any());

    when(pharmacies.countByIdIn(any())).thenReturn(0L);
    assertThatThrownBy(
            () ->
                service.createPlatform(
                    json.readTree(
                        "{\"code\":\"welcome10\",\"title\":\"Welcome offer\",\"discountType\":\"pct\",\"discountValue\":\"10\",\"pharmacyScope\":\"selected\",\"pharmacyIds\":[\""
                            + pharmacyId
                            + "\"]}"),
                    png()))
        .hasMessage(CouponRules.PHARMACY_MISSING);
    verify(documents, never()).put(any(), any(), any(), eq("image/png"));

    when(pharmacies.countByIdIn(any())).thenReturn(1L);
    var selected =
        service.createPlatform(
            json.readTree(
                "{\"code\":\"welcome10\",\"title\":\"Welcome offer\",\"discountType\":\"pct\",\"discountValue\":\"10\",\"pharmacyScope\":\"selected\",\"pharmacyIds\":[\""
                    + pharmacyId
                    + "\"]}"),
            png());
    assertThat(selected.coupon().pharmacyScope()).isEqualTo("selected");

    when(coupons.saveAndFlush(any()))
        .thenThrow(new DataIntegrityViolationException("insert coupon_code_key"));
    assertThatThrownBy(() -> service.createPlatform(json.readTree(couponJson()), png()))
        .hasMessage(CouponRules.CODE_TAKEN);
    verify(documents).delete("object-1");

    doThrow(new DataIntegrityViolationException("other")).when(coupons).saveAndFlush(any());
    assertThatThrownBy(() -> service.createPlatform(json.readTree(couponJson()), png()))
        .isInstanceOf(DataIntegrityViolationException.class);
    doThrow(new DataIntegrityViolationException(null, new RuntimeException("coupon_code_key")))
        .when(coupons)
        .saveAndFlush(any());
    assertThatThrownBy(() -> service.createPlatform(json.readTree(couponJson()), png()))
        .hasMessage(CouponRules.CODE_TAKEN);
    doThrow(new DataIntegrityViolationException(null, null)).when(coupons).saveAndFlush(any());
    assertThatThrownBy(() -> service.createPlatform(json.readTree(couponJson()), png()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void platformUpdateReplacesTheBannerAfterTheRowIsSaved() throws Exception {
    signIn(AccountKind.ADMIN, null, List.of(), List.of());
    Coupon row = stored("all", null, true, null);
    when(coupons.findByIdAndOwnerPharmacyIdIsNull(row.getId())).thenReturn(Optional.of(row));
    when(coupons.lockById(row.getId())).thenReturn(Optional.of(row));
    var kept = service.updatePlatform(row.getId(), json.readTree(couponJson()), null);
    assertThat(kept.coupon().banner().contentType()).isEqualTo("image/png");
    verify(documents, never()).put(any(), any(), any(), any());

    when(documents.put(any(), any(), any(), any())).thenReturn("old-key");
    service.updatePlatform(row.getId(), json.readTree(couponJson()), png());
    verify(documents, never()).delete(any());

    when(documents.put(any(), any(), any(), any())).thenReturn("object-1");
    var replaced = service.updatePlatform(row.getId(), json.readTree(couponJson()), png());
    assertThat(replaced.coupon().active()).isTrue();
    verify(documents).delete("old-key");

    when(coupons.findByIdAndOwnerPharmacyIdIsNull(any())).thenReturn(Optional.empty());
    assertThatThrownBy(
            () -> service.updatePlatform(UUID.randomUUID(), json.readTree(couponJson()), png()))
        .hasMessage(CouponRules.NOT_FOUND);

    when(coupons.findByIdAndOwnerPharmacyIdIsNull(row.getId())).thenReturn(Optional.of(row));
    when(coupons.lockById(row.getId())).thenReturn(Optional.empty());
    when(documents.put(any(), any(), any(), any())).thenReturn("object-1");
    assertThatThrownBy(
            () -> service.updatePlatform(row.getId(), json.readTree(couponJson()), png()))
        .hasMessage(CouponRules.NOT_FOUND);
    verify(documents).delete("object-1");
  }

  @Test
  void pharmacyOwnerBypassesKeysAndStaffNeedThem() throws Exception {
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(CouponRules.CREATE), List.of());
    assertThatThrownBy(() -> service.listPharmacy()).hasMessage(CouponRules.CANNOT_READ);
    signIn(AccountKind.PHARMACY_OWNER, "pending_admin", List.of(), List.of());
    assertThatThrownBy(() -> service.listPharmacy()).hasMessage(CouponRules.CANNOT_READ);
    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of(), List.of());
    CurrentPrincipal.set(
        new Principal(
            accountId,
            AccountKind.PHARMACY_OWNER,
            pharmacyId,
            true,
            false,
            "approved",
            List.of(),
            List.of()));
    assertThatThrownBy(() -> service.createPharmacy(json.readTree(couponJson()), png()))
        .hasMessage(CouponRules.CANNOT_CREATE);

    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of(), List.of());
    assertThat(service.listPharmacy().coupons()).isEmpty();
    Coupon row = stored("selected", pharmacyId, true, null);
    when(coupons.findByOwnerPharmacyIdOrderByCreatedAtDescIdDesc(pharmacyId))
        .thenReturn(List.of(row));
    assertThat(service.listPharmacy().coupons().get(0).banner().url())
        .isEqualTo("/pharmacies/" + pharmacyId + "/documents/" + CouponRules.slot(row.getId()));
    assertThat(service.listPharmacy().coupons().get(0).code()).isEqualTo("WELCOME10");

    var created = service.createPharmacy(json.readTree(couponJson("all")), png());
    assertThat(created.coupon().code()).isEqualTo("WELCOME10");
    verify(links)
        .save(
            org.mockito.ArgumentMatchers.argThat(link -> pharmacyId.equals(link.getPharmacyId())));

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(CouponRules.READ), List.of());
    assertThatThrownBy(() -> service.createPharmacy(json.readTree(couponJson()), png()))
        .hasMessage(CouponRules.CANNOT_CREATE);
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(CouponRules.UPDATE), List.of());
    assertThatThrownBy(() -> service.updatePharmacy(row.getId(), json.readTree(couponJson()), null))
        .hasMessage(CouponRules.NOT_FOUND);

    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of(), List.of());
    when(coupons.findByIdAndOwnerPharmacyId(row.getId(), pharmacyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.updatePharmacy(row.getId(), json.readTree(couponJson()), null))
        .hasMessage(CouponRules.NOT_FOUND);
    when(coupons.findByIdAndOwnerPharmacyId(row.getId(), pharmacyId)).thenReturn(Optional.of(row));
    assertThatThrownBy(() -> service.updatePharmacy(row.getId(), json.readTree(couponJson()), null))
        .hasMessage(CouponRules.NOT_FOUND);
    verify(documents, never()).delete(any());

    Coupon paused = stored("selected", pharmacyId, false, null);
    when(coupons.findByIdAndOwnerPharmacyId(paused.getId(), pharmacyId))
        .thenReturn(Optional.of(paused));
    when(coupons.lockById(paused.getId())).thenReturn(Optional.of(paused));
    var updated = service.updatePharmacy(paused.getId(), json.readTree(couponJson()), null);
    assertThat(updated.coupon().active()).isTrue();
  }

  @Test
  void customerListAndPreviewDoNotRedeem() throws Exception {
    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of(), List.of());
    assertThatThrownBy(() -> service.listForCustomer(pharmacyId.toString()))
        .hasMessage(CouponRules.DENIED);
    signIn(AccountKind.CUSTOMER, null, List.of(), List.of());
    assertThatThrownBy(() -> service.listForCustomer("no"))
        .hasMessage(CouponRules.PHARMACY_MISSING);
    assertThatThrownBy(() -> service.listForCustomer(pharmacyId.toString()))
        .hasMessage(CouponRules.PHARMACY_MISSING);
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(mock(Pharmacy.class)));
    assertThat(service.listForCustomer(pharmacyId.toString()).coupons()).isEmpty();
    Coupon row = stored("all", null, true, null);
    when(coupons.visibleAt(eq(pharmacyId), any())).thenReturn(List.of(row));
    assertThat(service.listForCustomer(pharmacyId.toString()).coupons().get(0).discountValue())
        .isEqualTo("10.00");
    assertThat(service.listForCustomer(pharmacyId.toString()).coupons().get(0).banner().url())
        .isEqualTo(
            "/pharmacies/"
                + CouponRules.PLATFORM_FILES
                + "/documents/"
                + CouponRules.slot(row.getId()));
    assertThat(
            service.listForCustomer(pharmacyId.toString()).coupons().get(0).banner().contentType())
        .isEqualTo("image/png");

    when(coupons.findByCode("WELCOME10")).thenReturn(Optional.of(row));
    Preview preview = service.preview(json.readTree("{\"code\":\"welcome10\",\"orderTotal\":500}"));
    assertThat(preview.discount()).isEqualTo("50.00");
    assertThat(preview.payable()).isEqualTo("450.00");
    assertThat(preview.orderTotal()).isEqualTo("500.00");
    verify(redemptions, never()).save(any());
    verify(redemptions, never()).saveAndFlush(any());

    assertThatThrownBy(() -> service.preview(null)).hasMessage(CouponRules.CODE_REQUIRED);
    when(coupons.findByCode("WELCOME10")).thenReturn(Optional.empty());
    assertThatThrownBy(
            () -> service.preview(json.readTree("{\"code\":\"welcome10\",\"orderTotal\":\"10\"}")))
        .hasMessage(CouponRules.NOT_RECOGNISED);

    Coupon paused = stored("all", null, false, null);
    when(coupons.findByCode("WELCOME10")).thenReturn(Optional.of(paused));
    assertThatThrownBy(
            () -> service.preview(json.readTree("{\"code\":\"welcome10\",\"orderTotal\":\"10\"}")))
        .hasMessage(CouponRules.NOT_ACTIVE);

    Coupon selected = stored("selected", pharmacyId, true, null);
    when(coupons.findByCode("WELCOME10")).thenReturn(Optional.of(selected));
    when(links.findByCouponId(selected.getId())).thenReturn(List.of());
    assertThatThrownBy(
            () ->
                service.preview(
                    json.readTree(
                        "{\"code\":\"welcome10\",\"orderTotal\":\"10\",\"pharmacyId\":\""
                            + pharmacyId
                            + "\"}")))
        .hasMessage(CouponRules.NOT_HERE);
  }

  @Test
  void redeemEnforcesCapsAndReplaysTheSameKey() {
    Coupon row = stored("all", null, true, "1");
    CouponRedemption existing =
        CouponRedemption.record(row.getId(), accountId, null, "key", clock.instant());
    when(redemptions.findByCustomerIdAndIdempotencyKey(accountId, "key"))
        .thenReturn(Optional.of(existing));
    Redemption replay = service.redeem(accountId, "OTHER", pharmacyId, "key");
    assertThat(replay.id()).isEqualTo(existing.getId());
    assertThat(replay.orderTotal()).isEqualTo("0.00");
    verify(coupons, never()).lockByCode(any());

    when(redemptions.findByCustomerIdAndIdempotencyKey(any(), any())).thenReturn(Optional.empty());
    when(coupons.lockByCode("WELCOME10")).thenReturn(Optional.of(row));
    when(redemptions.countByCouponId(row.getId())).thenReturn(1L);
    assertThatThrownBy(() -> service.redeem(accountId, "welcome10", null, "fresh"))
        .hasMessage(CouponRules.USE_LIMIT);

    Coupon open = stored("all", null, true, null);
    when(coupons.lockByCode("WELCOME10")).thenReturn(Optional.of(open));
    when(redemptions.countByCouponId(open.getId())).thenReturn(0L);
    when(redemptions.countByCouponIdAndCustomerId(open.getId(), accountId)).thenReturn(1L);
    Coupon once = stored("all", null, true, null);
    Map<String, Object> each = base();
    each.put("maxPerCustomer", "1");
    once =
        Coupon.create(
            once.getId(), null, CouponRules.create(each), "old-key", "image/png", clock.instant());
    when(coupons.lockByCode("WELCOME10")).thenReturn(Optional.of(once));
    when(redemptions.countByCouponId(once.getId())).thenReturn(0L);
    when(redemptions.countByCouponIdAndCustomerId(once.getId(), accountId)).thenReturn(1L);
    assertThatThrownBy(() -> service.redeem(accountId, "welcome10", null, "fresh"))
        .hasMessage(CouponRules.ALREADY);

    when(redemptions.countByCouponIdAndCustomerId(once.getId(), accountId)).thenReturn(0L);
    Redemption saved = service.redeem(accountId, " welcome10 ", null, " fresh ");
    assertThat(saved.discount()).isEqualTo("0.00");
    assertThat(saved.idempotencyKey()).isEqualTo("fresh");
    assertThat(saved.accountId()).isEqualTo(accountId);
    verify(redemptions).saveAndFlush(any());

    when(coupons.lockByCode(any())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.redeem(accountId, "missing1", null, "other"))
        .hasMessage(CouponRules.NOT_RECOGNISED);
    assertThatThrownBy(() -> service.redeem(accountId, " ", null, "other"))
        .hasMessage(CouponRules.CODE_REQUIRED);
    assertThatThrownBy(() -> service.redeem(accountId, "WELCOME10", null, null))
        .hasMessage(CouponRules.KEY_REQUIRED);

    Coupon inactive = stored("all", null, false, null);
    when(coupons.lockByCode("WELCOME10")).thenReturn(Optional.of(inactive));
    assertThatThrownBy(() -> service.redeem(accountId, "welcome10", null, "other"))
        .hasMessage(CouponRules.NOT_ACTIVE);

    when(coupons.lockByCode("WELCOME10")).thenReturn(Optional.of(open));
    when(redemptions.saveAndFlush(any()))
        .thenThrow(new DataIntegrityViolationException("coupon_redemption_key"));
    java.util.concurrent.atomic.AtomicInteger races =
        new java.util.concurrent.atomic.AtomicInteger();
    when(redemptions.findByCustomerIdAndIdempotencyKey(any(), any()))
        .thenAnswer(
            invocation -> {
              if ("race".equals(invocation.getArgument(1)) && races.incrementAndGet() > 1) {
                return Optional.of(existing);
              }
              return Optional.empty();
            });
    assertThat(service.redeem(accountId, "welcome10", null, "race").id())
        .isEqualTo(existing.getId());
    assertThat(
            CouponCommits.constraint(
                new RuntimeException("race", new RuntimeException("coupon_redemption_key")),
                "coupon_redemption_key"))
        .isTrue();
    assertThat(CouponCommits.constraint(new RuntimeException((String) null), "coupon_code_key"))
        .isFalse();

    when(redemptions.findByCustomerIdAndIdempotencyKey(accountId, "lost"))
        .thenReturn(Optional.empty());
    doThrow(new DataIntegrityViolationException("coupon_redemption_key"))
        .when(redemptions)
        .saveAndFlush(any());
    assertThatThrownBy(() -> service.redeem(accountId, "welcome10", null, "lost"))
        .isInstanceOf(DataIntegrityViolationException.class);
    doThrow(new DataIntegrityViolationException("nope")).when(redemptions).saveAndFlush(any());
    assertThatThrownBy(() -> service.redeem(accountId, "welcome10", null, "lost"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void quoteForACartDoesNotRedeem() {
    Coupon all = stored("all", null, true, null);
    when(coupons.findByCode("WELCOME10")).thenReturn(Optional.of(all));
    CouponRules.Quote quoted =
        service.quote(accountId, " welcome10 ", new BigDecimal("200.00"), List.of(pharmacyId));
    assertThat(quoted.problem()).isNull();
    assertThat(quoted.discount()).isEqualByComparingTo("20.00");

    when(coupons.findByCode("MISSING")).thenReturn(Optional.empty());
    assertThat(service.quote(accountId, "missing", new BigDecimal("10.00"), List.of()).problem())
        .isEqualTo(CouponRules.NOT_RECOGNISED);
    assertThatThrownBy(() -> service.quote(accountId, "  ", new BigDecimal("10.00"), List.of()))
        .isInstanceOf(ApiException.class)
        .hasMessage(CouponRules.CODE_REQUIRED);

    UUID other = UUID.randomUUID();
    Coupon selected = stored("selected", pharmacyId, true, null);
    when(coupons.findByCode("WELCOME10")).thenReturn(Optional.of(selected));
    when(links.findByCouponId(selected.getId()))
        .thenReturn(
            List.of(
                CouponPharmacy.link(selected.getId(), pharmacyId),
                CouponPharmacy.link(selected.getId(), other)));
    assertThat(service.quote(accountId, "WELCOME10", new BigDecimal("200.00"), null).problem())
        .isEqualTo(CouponRules.CHOOSE_PHARMACY);
    assertThat(service.quote(accountId, "WELCOME10", new BigDecimal("200.00"), List.of()).problem())
        .isEqualTo(CouponRules.CHOOSE_PHARMACY);
    UUID stranger = UUID.randomUUID();
    assertThat(
            service
                .quote(accountId, "WELCOME10", new BigDecimal("200.00"), List.of(stranger))
                .problem())
        .isEqualTo(CouponRules.NOT_HERE);
    assertThat(
            service
                .quote(
                    accountId, "WELCOME10", new BigDecimal("200.00"), List.of(pharmacyId, stranger))
                .problem())
        .isEqualTo(CouponRules.NOT_HERE);
    CouponRules.Quote both =
        service.quote(accountId, "WELCOME10", new BigDecimal("200.00"), List.of(pharmacyId, other));
    assertThat(both.problem()).isNull();
    assertThat(both.discount()).isEqualByComparingTo("20.00");
    verify(redemptions, never()).saveAndFlush(any());
  }

  private Coupon stored(String scope, UUID owner, boolean active, String uses) {
    Map<String, Object> fields = base();
    fields.put("pharmacyScope", scope);
    fields.put("active", active);
    if ("selected".equals(scope)) {
      fields.put("pharmacyIds", List.of(pharmacyId.toString()));
    }
    if (uses != null) {
      fields.put("maxRedemptions", uses);
    }
    Draft draft = CouponRules.create(fields);
    return Coupon.create(UUID.randomUUID(), owner, draft, "old-key", "image/png", clock.instant());
  }

  private Map<String, Object> base() {
    Map<String, Object> fields = new HashMap<>();
    fields.put("code", "welcome10");
    fields.put("title", "Welcome offer");
    fields.put("discountType", "pct");
    fields.put("discountValue", "10.00");
    return fields;
  }

  private void signIn(
      AccountKind kind, String status, List<String> permissions, List<String> subtypes) {
    CurrentPrincipal.set(
        new Principal(accountId, kind, pharmacyId, false, false, status, permissions, subtypes));
  }

  private static BannerUpload png() {
    return new BannerUpload("image/png", new byte[] {(byte) 0x89, 0x50});
  }

  private static BannerUpload jpg() {
    return new BannerUpload("image/jpg", new byte[] {1, 2});
  }

  private static String couponJson() {
    return couponJson("all");
  }

  private static String couponJson(String scope) {
    return "{\"code\":\"welcome10\",\"title\":\"Welcome offer\",\"discountType\":\"pct\",\"discountValue\":\"10.00\",\"pharmacyScope\":\""
        + scope
        + "\"}";
  }
}
