package in.medmate.pharmacy.domain.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.application.identity.AccountViews;
import in.medmate.pharmacy.application.identity.BootstrapTokens;
import in.medmate.pharmacy.domain.identity.AuthRules.Verdict;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.ApplicationInput;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.Bytes;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.DayHours;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.Extra;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.InvoiceInput;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.Licences;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.Preserved;
import in.medmate.pharmacy.domain.identity.PharmacyChecks.ProfileInput;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityRulesTest {

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");
  private static final Bytes PNG = new Bytes("image/png", new byte[] {1, 2, 3});
  private static final Bytes PDF = new Bytes("application/pdf", new byte[] {1});

  @Test
  void constructorsAndPhones() {
    new PhoneNumbers();
    new AuthRules();
    new PermissionCatalog();
    new AccessPolicy();
    new ReviewRules();
    new PageRules();
    new StaffRules();
    new PharmacyChecks();
    new BootstrapTokens();
    assertThat(PhoneNumbers.normalize(null)).isNull();
    assertThat(PhoneNumbers.normalize(" 98000 00001 ")).isEqualTo("+919800000001");
    assertThat(PhoneNumbers.normalize("+919800000001")).isEqualTo("+919800000001");
    assertThat(PhoneNumbers.normalize("123")).isNull();
    assertThat(PhoneNumbers.normalize("+911234567890")).isNull();
  }

  @Test
  void authRules() {
    assertThat(AuthRules.accountType(null)).isNull();
    assertThat(AuthRules.accountType(" ")).isNull();
    assertThat(AuthRules.accountType(" Platform ")).isEqualTo("platform");
    assertThat(AuthRules.accountType("nope")).isNull();
    assertThat(AuthRules.purpose(null)).isNull();
    assertThat(AuthRules.purpose(" ")).isNull();
    assertThat(AuthRules.purpose("pin-reset")).isEqualTo("pin_reset");
    assertThat(AuthRules.purpose("other")).isNull();
    assertThat(AuthRules.fourDigits(null)).isFalse();
    assertThat(AuthRules.fourDigits("12")).isFalse();
    assertThat(AuthRules.fourDigits("1234")).isTrue();
    assertThat(AuthRules.carriedAttempts(null, NOW, NOW)).isZero();
    assertThat(AuthRules.carriedAttempts(2, null, NOW)).isZero();
    assertThat(AuthRules.carriedAttempts(2, NOW, NOW)).isZero();
    assertThat(AuthRules.carriedAttempts(2, NOW.plusSeconds(5), NOW)).isEqualTo(2);
    assertThat(AuthRules.judge(5, NOW.plusSeconds(5), true, NOW)).isEqualTo(Verdict.TOO_MANY);
    assertThat(AuthRules.judge(0, null, true, NOW)).isEqualTo(Verdict.EXPIRED);
    assertThat(AuthRules.judge(0, NOW, true, NOW)).isEqualTo(Verdict.EXPIRED);
    assertThat(AuthRules.judge(0, NOW.plusSeconds(5), false, NOW)).isEqualTo(Verdict.MISMATCH);
    assertThat(AuthRules.judge(0, NOW.plusSeconds(5), true, NOW)).isEqualTo(Verdict.OK);
    assertThat(AuthRules.admit(null, NOW, 5).allowed()).isTrue();
    assertThat(
            AuthRules.admit(new AuthRules.Window(NOW.minus(AuthRules.SEND_WINDOW), 4), NOW, 5)
                .window()
                .count())
        .isEqualTo(1);
    assertThat(AuthRules.admit(new AuthRules.Window(NOW, 5), NOW.plusSeconds(1), 5).allowed())
        .isFalse();
    assertThat(
            AuthRules.admit(new AuthRules.Window(NOW, 1), NOW.plusSeconds(1), 5).window().count())
        .isEqualTo(2);
    assertThat(AuthRules.pinLocked(null, NOW)).isFalse();
    assertThat(AuthRules.pinLocked(NOW.plusSeconds(1), NOW)).isTrue();
    assertThat(AuthRules.pinLocked(NOW, NOW)).isFalse();
    assertThat(AuthRules.lockUntil(4, NOW)).isNull();
    assertThat(AuthRules.lockUntil(5, NOW)).isEqualTo(NOW.plus(AuthRules.PIN_LOCK));
    assertThat(PermissionCatalog.valid(null)).isFalse();
    assertThat(PermissionCatalog.valid("users:read")).isTrue();
    assertThat(PermissionCatalog.valid("nope")).isFalse();
  }

  @Test
  void accessReviewPageAndStaff() {
    UUID pharmacyId = UUID.randomUUID();
    Principal owner =
        principal(
            AccountKind.PHARMACY_OWNER, pharmacyId, false, "approved", List.of(), List.of("x"));
    assertThat(AccessPolicy.pharmacy(owner, pharmacyId, "invoice-settings:read")).isTrue();
    assertThat(AccessPolicy.pharmacy(disabled(owner), pharmacyId, "invoice-settings:read"))
        .isFalse();
    assertThat(AccessPolicy.pharmacy(owner, pharmacyId, null)).isFalse();
    assertThat(AccessPolicy.pharmacy(owner, null, "invoice-settings:read")).isFalse();
    assertThat(AccessPolicy.pharmacy(owner, UUID.randomUUID(), "invoice-settings:read")).isFalse();
    Principal pending =
        principal(
            AccountKind.PHARMACY_OWNER, pharmacyId, false, "incomplete", List.of(), List.of());
    assertThat(AccessPolicy.pharmacy(pending, pharmacyId, "invoice-settings:read")).isFalse();
    Principal staff =
        principal(
            AccountKind.PHARMACY_STAFF,
            pharmacyId,
            false,
            "approved",
            List.of("invoice-settings:read"),
            List.of());
    assertThat(AccessPolicy.pharmacy(staff, pharmacyId, "invoice-settings:read")).isTrue();
    assertThat(AccessPolicy.pharmacy(staff, pharmacyId, "invoice-settings:update")).isFalse();
    Principal customer = principal(AccountKind.CUSTOMER, null, false, null, List.of(), List.of());
    assertThat(AccessPolicy.pharmacy(customer, pharmacyId, "invoice-settings:read")).isFalse();
    Principal admin = principal(AccountKind.ADMIN, null, false, null, List.of(), List.of());
    assertThat(AccessPolicy.complianceReader(admin)).isTrue();
    assertThat(AccessPolicy.complianceReader(disabled(admin))).isFalse();
    Principal compliance =
        principal(AccountKind.PLATFORM_STAFF, null, false, null, List.of(), List.of("compliance"));
    assertThat(AccessPolicy.complianceReader(compliance)).isTrue();
    assertThat(AccessPolicy.complianceReader(customer)).isFalse();
    assertThat(AccessPolicy.ownerReader(admin)).isTrue();
    assertThat(AccessPolicy.ownerReader(disabled(admin))).isFalse();
    assertThat(AccessPolicy.ownerReader(compliance)).isTrue();
    assertThat(
            AccessPolicy.ownerReader(
                principal(AccountKind.PLATFORM_STAFF, null, false, null, List.of(), List.of())))
        .isFalse();
    assertThat(AccessPolicy.enabledAdmin(admin)).isTrue();
    assertThat(AccessPolicy.enabledAdmin(disabled(admin))).isFalse();
    assertThat(AccessPolicy.enabledAdmin(customer)).isFalse();
    assertThat(AccessPolicy.documentReader(disabled(admin), pharmacyId)).isFalse();
    assertThat(AccessPolicy.documentReader(admin, pharmacyId)).isTrue();
    assertThat(AccessPolicy.documentReader(compliance, pharmacyId)).isTrue();
    assertThat(AccessPolicy.documentReader(owner, pharmacyId)).isTrue();
    assertThat(AccessPolicy.documentReader(owner, UUID.randomUUID())).isFalse();
    assertThat(AccessPolicy.documentReader(staff, pharmacyId)).isFalse();
    assertThat(AccessPolicy.queueStatuses(null))
        .containsExactly("pending_compliance", "pending_admin");
    assertThat(AccessPolicy.queueStatuses(" "))
        .containsExactly("pending_compliance", "pending_admin");
    assertThat(AccessPolicy.queueStatuses("pending_compliance"))
        .containsExactly("pending_compliance");
    assertThat(AccessPolicy.queueStatuses("pending_admin")).containsExactly("pending_admin");
    Principal plainStaff =
        principal(AccountKind.PLATFORM_STAFF, null, false, null, List.of(), List.of("sales"));
    assertThat(AccessPolicy.complianceReader(plainStaff)).isFalse();
    Principal rider =
        principal(AccountKind.RIDER, pharmacyId, false, "approved", List.of(), List.of());
    assertThat(AccessPolicy.pharmacy(rider, pharmacyId, "invoice-settings:read")).isFalse();
    Principal ownerWithoutPharmacy =
        principal(AccountKind.PHARMACY_OWNER, null, false, null, List.of(), List.of());
    assertThat(AccessPolicy.documentReader(ownerWithoutPharmacy, pharmacyId)).isFalse();
    assertThat(AccessPolicy.queueStatuses("approved")).isEmpty();
    assertThat(ReviewRules.submit("incomplete")).isEqualTo("pending_compliance");
    assertThat(ReviewRules.submit("rejected")).isEqualTo("pending_compliance");
    assertThat(ReviewRules.submit("approved")).isNull();
    assertThat(ReviewRules.decision(null)).isNull();
    assertThat(ReviewRules.decision(" ")).isNull();
    assertThat(ReviewRules.decision(" Approve ")).isEqualTo("approve");
    assertThat(ReviewRules.decision("nope")).isNull();
    assertThat(ReviewRules.commentProblem(null, "x")).isEqualTo("Decision is required");
    assertThat(ReviewRules.commentProblem("approve", "x".repeat(2001)))
        .isEqualTo("Comment is too long");
    assertThat(ReviewRules.commentProblem("reject", " ")).isEqualTo("A comment is required");
    assertThat(ReviewRules.commentProblem("reject", null)).isEqualTo("A comment is required");
    assertThat(ReviewRules.commentProblem("approve", null)).isNull();
    assertThat(ReviewRules.commentProblem("approve", "Looks good")).isNull();
    assertThat(ReviewRules.commentProblem("reject", "Licence is expired")).isNull();
    assertThat(AccessPolicy.ownerReader(customer)).isFalse();
    assertThat(
            AccessPolicy.documentReader(
                principal(AccountKind.PLATFORM_STAFF, null, false, null, List.of(), List.of()),
                pharmacyId))
        .isFalse();
    assertThat(ReviewRules.compliance("approved", "approve")).isNull();
    assertThat(ReviewRules.compliance("pending_compliance", "approve")).isEqualTo("pending_admin");
    assertThat(ReviewRules.compliance("pending_compliance", "reject")).isEqualTo("rejected");
    assertThat(ReviewRules.admin("pending_compliance", "approve")).isNull();
    assertThat(ReviewRules.admin("pending_admin", "approve")).isEqualTo("approved");
    assertThat(ReviewRules.admin("pending_admin", "reject")).isEqualTo("rejected");
    assertThat(ReviewRules.blockState(true, true)).isEqualTo("blocked");
    assertThat(ReviewRules.blockState(false, true)).isEqualTo("requested");
    assertThat(ReviewRules.blockState(false, false)).isEqualTo("clear");
    assertThat(ReviewRules.blockReason(null)).isNull();
    assertThat(ReviewRules.blockReason("  ")).isNull();
    assertThat(ReviewRules.blockReason("x".repeat(2001))).isNull();
    assertThat(ReviewRules.blockReason(" licence ")).isEqualTo("licence");
    assertThat(PageRules.parse(null, null).page()).isEqualTo(1);
    assertThat(PageRules.parse(" ", " ").size()).isEqualTo(25);
    assertThat(PageRules.parse("2", "10").page()).isEqualTo(2);
    assertThat(PageRules.parse("0", "10")).isNull();
    assertThat(PageRules.parse("1", "0")).isNull();
    assertThat(PageRules.parse("1", "101")).isNull();
    assertThat(PageRules.parse("nope", "10")).isNull();
    assertThat(StaffRules.displayName(null)).isNull();
    assertThat(StaffRules.displayName(" ")).isNull();
    assertThat(StaffRules.displayName("x".repeat(81))).isNull();
    assertThat(StaffRules.displayName(" Ada ")).isEqualTo("Ada");
    assertThat(StaffRules.subtypesProblem(null)).isEqualTo("Choose a staff subtype");
    assertThat(StaffRules.subtypesProblem(List.of())).isEqualTo("Choose a staff subtype");
    assertThat(StaffRules.subtypesProblem(List.of("nope")))
        .isEqualTo("Staff subtype is not recognised");
    assertThat(StaffRules.subtypesProblem(List.of("compliance"))).isNull();
    assertThat(StaffRules.permissionsProblem(null)).isNull();
    assertThat(StaffRules.permissionsProblem(List.of("nope")))
        .isEqualTo("Permission key is invalid");
    assertThat(StaffRules.permissionsProblem(List.of("users:read"))).isNull();
    assertThat(StaffRules.distinct(null)).isEmpty();
    assertThat(StaffRules.distinct(java.util.Arrays.asList("a", null, "a"))).containsExactly("a");
    assertThat(BootstrapTokens.matches("secret", null)).isFalse();
    assertThat(BootstrapTokens.matches("secret", "Basic secret")).isFalse();
    assertThat(BootstrapTokens.matches(null, "Bearer secret")).isFalse();
    assertThat(BootstrapTokens.matches(" ", "Bearer secret")).isFalse();
    assertThat(BootstrapTokens.matches("secret", "Bearer    ")).isFalse();
    assertThat(BootstrapTokens.matches("secret", "Bearer other")).isFalse();
    assertThat(BootstrapTokens.matches("secret", "Bearer secret")).isTrue();
  }

  @Test
  void pharmacyFieldChecks() {
    assertThat(
            PharmacyChecks.applicationProblem(valid().name("").build(), "+919800000001", Set.of()))
        .isEqualTo("Pharmacy name is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().name("x".repeat(161)).build(), "+919800000001", Set.of()))
        .isEqualTo("Pharmacy name is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().tagline("x".repeat(161)).build(), "+919800000001", Set.of()))
        .isEqualTo("Tagline is too long");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().registrationType("nope").build(), "+919800000001", Set.of()))
        .isEqualTo("Registration type is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().registrationType(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Registration type is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().pharmacyType(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Pharmacy type is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().industry(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Industry is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().email("bad").build(), "+919800000001", Set.of()))
        .isEqualTo("Email is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().email(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Email is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().email("x".repeat(160) + "@a.co").build(), "+919800000001", Set.of()))
        .isEqualTo("Email is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().address(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Billing address is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().address("x".repeat(301)).build(), "+919800000001", Set.of()))
        .isEqualTo("Billing address is required");
    assertThat(
            PharmacyChecks.applicationProblem(valid().city(" ").build(), "+919800000001", Set.of()))
        .isEqualTo("City is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().city("x".repeat(81)).build(), "+919800000001", Set.of()))
        .isEqualTo("City is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().state(null).build(), "+919800000001", Set.of()))
        .isEqualTo("State is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().pincode("000000").build(), "+919800000001", Set.of()))
        .isEqualTo("Pincode is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().pincode(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Pincode is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().latitude(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Pin your pharmacy on the map");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().longitude(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Pin your pharmacy on the map");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().latitude(Double.NaN).build(), "+919800000001", Set.of()))
        .isEqualTo("Latitude is out of range");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().latitude(91.0).build(), "+919800000001", Set.of()))
        .isEqualTo("Latitude is out of range");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().longitude(Double.POSITIVE_INFINITY).build(), "+919800000001", Set.of()))
        .isEqualTo("Longitude is out of range");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().longitude(181.0).build(), "+919800000001", Set.of()))
        .isEqualTo("Longitude is out of range");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().businessTypes(List.of("nope")).build(), "+919800000001", Set.of()))
        .isEqualTo("Business type is not recognised");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().gstin("bad").build(), "+919800000001", Set.of()))
        .isEqualTo("Enter a valid GSTIN");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().gstin(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Enter a valid GSTIN");
    assertThat(
            PharmacyChecks.applicationProblem(valid().gst(null).build(), "+919800000001", Set.of()))
        .isEqualTo("GST certificate is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().gst(new Bytes("text/plain", new byte[] {1})).build(),
                "+919800000001",
                Set.of()))
        .isEqualTo("GST certificate must be an image or PDF");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid()
                    .gst(new Bytes("image/jpg", new byte[PharmacyChecks.DOCUMENT_MAX + 1]))
                    .build(),
                "+919800000001",
                Set.of()))
        .isEqualTo("GST certificate is too large");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().gst(null).pan(null).build(), "+919800000001", Set.of("gst")))
        .isEqualTo("PAN number is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().pan(null).build(), "+919800000001", Set.of("gst")))
        .isEqualTo("PAN number is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().panCard(new Bytes("text/plain", new byte[] {1})).build(),
                "+919800000001",
                Set.of("gst")))
        .isEqualTo("PAN card must be an image or PDF");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().drugLicenceNo(" ").build(), "+919800000001", Set.of()))
        .isEqualTo("Drug licence number is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().drugLicenceNo("x".repeat(41)).build(), "+919800000001", Set.of()))
        .isEqualTo("Drug licence number is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().drugLicence(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Drug licence is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().fssaiNo(null).build(), "+919800000001", Set.of("drug-licence")))
        .isEqualTo("FSSAI licence number is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().tradeLicenceNo(null).build(),
                "+919800000001",
                Set.of("drug-licence", "fssai")))
        .isEqualTo("Trade licence number is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().pharmacistName(" ").build(), "+919800000001", Set.of()))
        .isEqualTo("Registered pharmacist name is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().pharmacistName("x".repeat(161)).build(), "+919800000001", Set.of()))
        .isEqualTo("Registered pharmacist name is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().pharmacistCertificate(new Bytes(null, new byte[] {1})).build(),
                "+919800000001",
                Set.of()))
        .isEqualTo("Pharmacist certificate must be an image or PDF");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().invoicePrefix("bad prefix").build(), "+919800000001", Set.of()))
        .isEqualTo("Invoice prefix is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().invoicePrefix(null).build(), "+919800000001", Set.of()))
        .isEqualTo("Invoice prefix is required");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().signature(new Bytes("application/pdf", new byte[] {1})).build(),
                "+919800000001",
                Set.of()))
        .isEqualTo("Signature must be an image");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid()
                    .signature(new Bytes("image/png", new byte[PharmacyChecks.IMAGE_MAX + 1]))
                    .build(),
                "+919800000001",
                Set.of()))
        .isEqualTo("Signature is too large");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().signature(null).build(), "+919800000001", Set.of("signature")))
        .isEqualTo("Terms are too long".equals("no") ? "" : null);
    ApplicationInput storedSignature = valid().signature(null).terms("x".repeat(4001)).build();
    assertThat(
            PharmacyChecks.applicationProblem(
                storedSignature, "+919800000001", Set.of("signature")))
        .isEqualTo("Terms are too long");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().lowStockAlerts(false).build(), "+919800000001", Set.of()))
        .isEqualTo("Low-stock alerts stay on");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().phone("123").build(), "+919800000001", Set.of()))
        .isEqualTo("Phone number cannot be changed");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().phone("+919800000002").build(), "+919800000001", Set.of()))
        .isEqualTo("Phone number cannot be changed");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().phone(" ").build(), "+919800000001", Set.of()))
        .isNull();
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().phone("+919800000001").build(), "+919800000001", Set.of()))
        .isNull();
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().logo(new Bytes("application/pdf", new byte[] {1})).build(),
                "+919800000001",
                Set.of()))
        .isEqualTo("Logo must be an image");
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().storedSlotsWorkaround().build(), "+919800000001", null))
        .isNull();
    assertThat(PharmacyChecks.media(null)).isEmpty();
    assertThat(PharmacyChecks.media("image/jpg; charset=utf-8")).isEqualTo("image/jpeg");
    assertThat(PharmacyChecks.media("IMAGE/PNG")).isEqualTo("image/png");
    assertThat(PharmacyChecks.flag(null)).isFalse();
    assertThat(PharmacyChecks.flag(false)).isFalse();
    assertThat(PharmacyChecks.flag(true)).isTrue();
    assertThat(PharmacyChecks.upper(null)).isEmpty();
    assertThat(PharmacyChecks.upper(" ab ")).isEqualTo("AB");
    assertThat(PharmacyChecks.trimToNull(null)).isNull();
    assertThat(PharmacyChecks.trimToNull(" ")).isNull();
    assertThat(PharmacyChecks.trimToNull(" a ")).isEqualTo("a");
    assertThat(PharmacyChecks.lowerEmail("A@B.CO")).isEqualTo("a@b.co");
    assertThat(PharmacyChecks.businessTypesJson(null)).isEqualTo("[]");
    assertThat(PharmacyChecks.businessTypesJson(List.of())).isEqualTo("[]");
    assertThat(PharmacyChecks.businessTypesJson(List.of("A\"B", "C\\D"))).contains("\\\"");
    assertThat(PharmacyChecks.extrasJson(null)).isEqualTo("[]");
    assertThat(PharmacyChecks.extrasJson(List.of())).isEqualTo("[]");
    assertThat(PharmacyChecks.extrasJson(List.of(new Extra("a\"b", "c")))).contains("a\\\"b");
  }

  @Test
  void hoursExtrasInvoiceAndProfile() {
    assertThat(PharmacyChecks.readHours(null).value()).isNull();
    assertThat(PharmacyChecks.readHours(" ").error()).isNull();
    assertThat(PharmacyChecks.readHours("nope").error()).isEqualTo("Opening hours are not valid.");
    assertThat(PharmacyChecks.readHours("null").error()).isEqualTo("Opening hours are not valid.");
    assertThat(PharmacyChecks.readHours("[null]").error())
        .isEqualTo("Opening hours are not valid.");
    assertThat(PharmacyChecks.hoursProblem(null)).isNull();
    assertThat(PharmacyChecks.hoursProblem(List.of()))
        .isEqualTo("Opening hours must cover each day once");
    assertThat(PharmacyChecks.hoursProblem(seven(new DayHours("monday", false, "09:00", "18:00"))))
        .isEqualTo("Opening hours must cover each day once");
    List<DayHours> missingDay = week(false);
    missingDay.set(0, new DayHours(null, false, "09:00", "18:00"));
    assertThat(PharmacyChecks.hoursProblem(missingDay))
        .isEqualTo("Opening hours must cover each day once");
    List<DayHours> unknownDay = week(false);
    unknownDay.set(0, new DayHours("funday", false, "09:00", "18:00"));
    assertThat(PharmacyChecks.hoursProblem(unknownDay))
        .isEqualTo("Opening hours must cover each day once");
    List<DayHours> duplicate = new ArrayList<>(week(false));
    duplicate.set(1, new DayHours("monday", false, "09:00", "18:00"));
    assertThat(PharmacyChecks.hoursProblem(duplicate))
        .isEqualTo("Opening hours must cover each day once");
    assertThat(PharmacyChecks.hoursProblem(seven(new DayHours(null, false, "09:00", "18:00"))))
        .isEqualTo("Opening hours must cover each day once");
    assertThat(PharmacyChecks.hoursProblem(weekClosed("09:00", null)))
        .isEqualTo("A closed day has no opening times");
    assertThat(PharmacyChecks.hoursProblem(weekClosed(null, "18:00")))
        .isEqualTo("A closed day has no opening times");
    assertThat(PharmacyChecks.hoursProblem(weekOpen(null, "18:00")))
        .isEqualTo("Open and close times are required");
    assertThat(PharmacyChecks.hoursProblem(weekOpen("09:00", " ")))
        .isEqualTo("Open and close times are required");
    assertThat(PharmacyChecks.hoursProblem(weekOpen("25:00", "26:00")))
        .isEqualTo("Opening time is not valid");
    assertThat(PharmacyChecks.hoursProblem(weekOpen("09:00", "bad")))
        .isEqualTo("Opening time is not valid");
    assertThat(PharmacyChecks.hoursProblem(weekOpen("18:00", "09:00")))
        .isEqualTo("Open time must be before close time");
    assertThat(PharmacyChecks.hoursProblem(weekOpen("09:00", "09:00")))
        .isEqualTo("Open time must be before close time");
    assertThat(PharmacyChecks.readHours("[{\"day\":\"monday\",\"closed\":true}]").error())
        .isEqualTo("Opening hours must cover each day once");
    assertThat(PharmacyChecks.readExtras("[{\"label\":\"\",\"value\":\"a\"}]").error())
        .isEqualTo("Extra detail label is required");
    assertThat(PharmacyChecks.readHours(hoursJson()).error()).isNull();
    assertThat(PharmacyChecks.readHours(hoursJson()).value()).hasSize(7);
    assertThat(PharmacyChecks.readExtras(null).value()).isEmpty();
    assertThat(PharmacyChecks.readExtras(" ").error()).isNull();
    assertThat(PharmacyChecks.readExtras("{").error()).isEqualTo("Extra details are not valid.");
    assertThat(PharmacyChecks.readExtras("null").error()).isEqualTo("Extra details are not valid.");
    assertThat(PharmacyChecks.readExtras("[null]").error())
        .isEqualTo("Extra details are not valid.");
    assertThat(
            PharmacyChecks.profileProblem(
                profile(List.of(new Extra(null, "a"))),
                "+919800000001",
                Set.of(),
                preserved("pharmacy")))
        .isEqualTo("Extra detail label is required");
    List<Extra> many = new ArrayList<>();
    for (int i = 0; i < 21; i++) {
      many.add(new Extra("l", "v"));
    }
    assertThat(
            PharmacyChecks.profileProblem(
                profile(many), "+919800000001", Set.of(), preserved("pharmacy")))
        .isEqualTo("Too many extra details");
    assertThat(
            PharmacyChecks.profileProblem(
                profile(List.of(new Extra(" ", "v"))),
                "+919800000001",
                Set.of(),
                preserved("pharmacy")))
        .isEqualTo("Extra detail label is required");
    assertThat(
            PharmacyChecks.profileProblem(
                profile(List.of(new Extra("l", " "))),
                "+919800000001",
                Set.of(),
                preserved("pharmacy")))
        .isEqualTo("Extra detail value is required");
    assertThat(
            PharmacyChecks.profileProblem(
                profile(List.of(new Extra("x".repeat(81), "v"))),
                "+919800000001",
                Set.of(),
                preserved("pharmacy")))
        .isEqualTo("Extra detail label is too long");
    assertThat(
            PharmacyChecks.profileProblem(
                profile(List.of(new Extra("l", "x".repeat(201)))),
                "+919800000001",
                Set.of(),
                preserved("pharmacy")))
        .isEqualTo("Extra detail value is too long");
    assertThat(
            PharmacyChecks.profileProblem(
                profile(null), "+919800000001", Set.of("signature"), preserved(null)))
        .isNull();
    assertThat(
            PharmacyChecks.profileProblem(
                profile(List.of()), "+919800000001", Set.of("signature"), preserved("nope")))
        .isNull();
    ProfileInput banner = profile(List.of());
    assertThat(
            PharmacyChecks.profileProblem(
                withBanner(banner, new Bytes("application/pdf", new byte[] {1})),
                "+919800000001",
                Set.of("signature"),
                preserved("pharmacy")))
        .isEqualTo("Banner must be an image");
    assertThat(PharmacyChecks.needsReview(licences(), withoutFiles(profile(List.of())))).isFalse();
    assertThat(
            PharmacyChecks.needsReview(
                new Licences("other", "ABCDE1234F", "DL", "FS", "TR", "Ada"), profile(List.of())))
        .isTrue();
    assertThat(
            PharmacyChecks.needsReview(
                new Licences("29ABCDE1234F1Z5", "other", "DL", "FS", "TR", "Ada"),
                profile(List.of())))
        .isTrue();
    assertThat(
            PharmacyChecks.needsReview(
                new Licences("29ABCDE1234F1Z5", "ABCDE1234F", "X", "FS", "TR", "Ada"),
                profile(List.of())))
        .isTrue();
    assertThat(
            PharmacyChecks.needsReview(
                new Licences("29ABCDE1234F1Z5", "ABCDE1234F", "DL", "X", "TR", "Ada"),
                profile(List.of())))
        .isTrue();
    assertThat(
            PharmacyChecks.needsReview(
                new Licences("29ABCDE1234F1Z5", "ABCDE1234F", "DL", "FS", "X", "Ada"),
                profile(List.of())))
        .isTrue();
    assertThat(
            PharmacyChecks.needsReview(
                new Licences("29ABCDE1234F1Z5", "ABCDE1234F", "DL", "FS", "TR", "Bea"),
                profile(List.of())))
        .isTrue();
    assertThat(PharmacyChecks.needsReview(licences(), withGst(profile(List.of()), PNG))).isTrue();
    assertThat(PharmacyChecks.invoiceProblem(invoice().template("nope").build(), true))
        .isEqualTo("Invoice template is not recognised");
    assertThat(PharmacyChecks.invoiceProblem(invoice().template(null).build(), true))
        .isEqualTo("Invoice template is not recognised");
    assertThat(PharmacyChecks.invoiceProblem(invoice().accent(null).build(), true))
        .isEqualTo("Accent colour is not valid");
    assertThat(PharmacyChecks.invoiceProblem(invoice().accent("red").build(), true))
        .isEqualTo("Accent colour is not valid");
    assertThat(PharmacyChecks.invoiceProblem(invoice().title(" ").build(), true))
        .isEqualTo("Document title is required");
    assertThat(PharmacyChecks.invoiceProblem(invoice().title("x".repeat(81)).build(), true))
        .isEqualTo("Document title is too long");
    assertThat(PharmacyChecks.invoiceProblem(invoice().prefix(null).build(), true))
        .isEqualTo("Invoice prefix is required");
    assertThat(PharmacyChecks.invoiceProblem(invoice().signatory(null).build(), true))
        .isEqualTo("Signatory label is required");
    assertThat(PharmacyChecks.invoiceProblem(invoice().signatory("x".repeat(81)).build(), true))
        .isEqualTo("Signatory label is too long");
    assertThat(PharmacyChecks.invoiceProblem(invoice().bankLine("x".repeat(161)).build(), true))
        .isEqualTo("Bank details are too long");
    assertThat(PharmacyChecks.invoiceProblem(invoice().showLogo(null).build(), true))
        .isEqualTo("Show logo is required");
    assertThat(PharmacyChecks.invoiceProblem(invoice().showStamp(null).build(), true))
        .isEqualTo("Show stamp is required");
    assertThat(PharmacyChecks.invoiceProblem(invoice().showBank(null).build(), true))
        .isEqualTo("Print bank details is required");
    assertThat(PharmacyChecks.invoiceProblem(invoice().terms("x".repeat(4001)).build(), true))
        .isEqualTo("Terms are too long");
    assertThat(
            PharmacyChecks.invoiceProblem(
                invoice().logo(new Bytes("application/pdf", new byte[] {1})).build(), true))
        .isEqualTo("Logo must be an image");
    assertThat(PharmacyChecks.invoiceProblem(invoice().signature(null).build(), false))
        .isEqualTo("Signature is required");
    assertThat(PharmacyChecks.invoiceProblem(invoice().build(), true)).isNull();
    assertThat(PharmacyChecks.signatureReplaced(invoice().build())).isTrue();
    assertThat(PharmacyChecks.signatureReplaced(invoice().signature(null).build())).isFalse();
    assertThat(
            PharmacyChecks.signatureReplaced(
                invoice().signature(new Bytes("image/png", new byte[0])).build()))
        .isFalse();
    AccountViews views = new AccountViews();
    assertThat(AccountViews.rejection("approved", null)).isNull();
    Pharmacy rejected = new Pharmacy(UUID.randomUUID(), UUID.randomUUID(), NOW);
    assertThat(AccountViews.rejection("rejected", rejected)).isNull();
    rejected.decide("rejected", "admin", " ");
    assertThat(AccountViews.rejection("rejected", rejected)).isNull();
    rejected.decide("rejected", "admin", "no");
    assertThat(AccountViews.rejection("rejected", rejected).comment()).isEqualTo("no");
    assertThat(AccountViews.pinSetupRequired(AccountKind.PHARMACY_OWNER, "approved", false))
        .isTrue();
    assertThat(AccountViews.pinSetupRequired(AccountKind.PHARMACY_STAFF, "approved", false))
        .isFalse();
    assertThat(AccountViews.pinSetupRequired(AccountKind.PHARMACY_OWNER, "incomplete", false))
        .isFalse();
    assertThat(AccountViews.pinSetupRequired(AccountKind.PHARMACY_OWNER, "approved", true))
        .isFalse();
    for (AccountKind kind : AccountKind.values()) {
      assertThat(AccountViews.wire(kind)).isNotBlank();
      AccountViews.role(kind);
    }
    assertThat(views.strings(null)).isEmpty();
    assertThat(views.strings(" ")).isEmpty();
    assertThat(views.strings("null")).isEmpty();
    assertThat(views.strings("[null,\"A\"]")).containsExactly("A");
    assertThatThrownBy(() -> views.strings("{")).isInstanceOf(IllegalStateException.class);
    assertThat(views.extras(" ")).isEmpty();
    assertThatThrownBy(() -> views.extras("{")).isInstanceOf(IllegalStateException.class);
    assertThat(views.hours(List.of())).isEmpty();
    Pharmacy pharmacy = new Pharmacy(UUID.randomUUID(), UUID.randomUUID(), NOW);
    pharmacy.applySubmission(draft(), NOW);
    assertThat(views.joinedAddress(pharmacy)).contains("Bengaluru");
    assertThat(views.createdAt(pharmacy)).isEqualTo(NOW);
    pharmacy.applyProfile(draft(), false, NOW);
    pharmacy.applyProfile(draft(), true, NOW);
    pharmacy.applyInvoice(
        new Pharmacy.InvoiceDraft(
            "modern", "#112233", "Bill", "MM", "Sign", "", false, "", true, false),
        false,
        NOW);
    pharmacy.applyInvoice(
        new Pharmacy.InvoiceDraft(
            "modern", "#112233", "Bill", "MM", "Sign", "", false, "", true, false),
        true,
        NOW);
  }

  @Test
  void checksCoverTheRemainingFalseSides() {
    String phone = "+919800000001";
    assertThat(PharmacyChecks.applicationProblem(valid().tagline(null).build(), phone, Set.of()))
        .isNull();
    assertThat(
            PharmacyChecks.applicationProblem(
                valid().pharmacyType("nope").build(), phone, Set.of()))
        .isEqualTo("Pharmacy type is required");
    assertThat(PharmacyChecks.applicationProblem(valid().industry("nope").build(), phone, Set.of()))
        .isEqualTo("Industry is required");
    assertThat(PharmacyChecks.applicationProblem(valid().state("nope").build(), phone, Set.of()))
        .isEqualTo("State is required");
    assertThat(
            PharmacyChecks.applicationProblem(valid().businessTypes(null).build(), phone, Set.of()))
        .isNull();
    assertThat(PharmacyChecks.applicationProblem(valid().pan("not-a-pan").build(), phone, Set.of()))
        .isEqualTo("PAN number is required");
    assertThat(
            PharmacyChecks.applicationProblem(valid().opening(List.of()).build(), phone, Set.of()))
        .isEqualTo("Opening hours must cover each day once");
    assertThat(PharmacyChecks.applicationProblem(valid().latitude(-91.0).build(), phone, Set.of()))
        .isEqualTo("Latitude is out of range");
    assertThat(
            PharmacyChecks.applicationProblem(valid().longitude(-181.0).build(), phone, Set.of()))
        .isEqualTo("Longitude is out of range");
    assertThat(PharmacyChecks.profileProblem(renamed(""), phone, Set.of(), preserved("pharmacy")))
        .isEqualTo("Pharmacy name is required");
    assertThat(
            PharmacyChecks.profileProblem(
                profile(java.util.Arrays.asList((Extra) null)),
                phone,
                Set.of(),
                preserved("pharmacy")))
        .isEqualTo("Extra detail label is required");
    assertThat(
            PharmacyChecks.profileProblem(
                profile(List.of(new Extra("Hours", "9 to 6"))),
                phone,
                Set.of("signature"),
                preserved("pharmacy")))
        .isNull();
    assertThat(
            PharmacyChecks.readExtras(
                    "[{\"label\":\"a\",\"value\":\"b\"},{\"label\":\"c\",\"value\":\"d\"}]")
                .error())
        .isNull();
    assertThat(
            PharmacyChecks.readExtras(
                    "[{\"label\":\"a\",\"value\":\"b\"},{\"label\":\"c\",\"value\":\"d\"}]")
                .value())
        .hasSize(2);
    assertThat(PharmacyChecks.extrasJson(List.of(new Extra("a", "b"), new Extra("c", "d"))))
        .contains(",");
    ProfileInput bare = withoutFiles(profile(List.of()));
    assertThat(PharmacyChecks.needsReview(licences(), withGst(bare, new Bytes("image/png", null))))
        .isFalse();
    for (String slot : List.of("pan", "drug", "fssai", "trade", "certificate")) {
      assertThat(PharmacyChecks.needsReview(licences(), onlyUpload(bare, slot))).isTrue();
    }
    assertThat(
            PharmacyChecks.needsReview(
                new Licences(null, "ABCDE1234F", "DL", "FS", "TR", "Ada"), bare))
        .isTrue();
    assertThat(
            PharmacyChecks.needsReview(
                new Licences("29ABCDE1234F1Z5", "ABCDE1234F", null, "FS", "TR", "Ada"), bare))
        .isTrue();
    assertThat(PharmacyChecks.invoiceProblem(invoice().prefix("bad prefix").build(), true))
        .isEqualTo("Invoice prefix is required");
    assertThat(PharmacyChecks.invoiceProblem(invoice().bankLine(null).terms(null).build(), true))
        .isNull();
    AccountViews views = new AccountViews();
    Account account = new Account(UUID.randomUUID(), phone, "pharmacy", "Ada", NOW);
    assertThat(
            views
                .account(account, null, AccountKind.CUSTOMER, List.of(), List.of(), false)
                .pharmacyId())
        .isNull();
    Pharmacy stored = new Pharmacy(UUID.randomUUID(), account.getId(), NOW);
    stored.applySubmission(draft(), NOW);
    assertThat(
            views
                .account(account, stored, AccountKind.PHARMACY_OWNER, List.of(), List.of(), true)
                .pharmacyId())
        .isEqualTo(stored.getId());
    assertThat(
            views
                .staff(account, stored.getId(), List.of("compliance"), List.of("users:read"), true)
                .pinSet())
        .isTrue();
    assertThat(AccountViews.rejection("rejected", null)).isNull();
    assertThat(views.extras("[{\"label\":\"a\",\"value\":\"b\"}]"))
        .containsExactly(new AccountViews.ExtraView("a", "b"));
    assertThat(
            views.hours(
                List.of(
                    new PharmacyHour(UUID.randomUUID(), stored.getId(), "nope", true, null, null),
                    new PharmacyHour(
                        UUID.randomUUID(), stored.getId(), "monday", false, "09:00", "18:00"))))
        .containsExactly(new AccountViews.HourView("monday", false, "09:00", "18:00"));
  }

  private static Pharmacy.OutletDraft draft() {
    return new Pharmacy.OutletDraft(
        "Care",
        null,
        "a@b.co",
        "Road",
        "Bengaluru",
        "Karnataka",
        "560001",
        12.9,
        77.5,
        "[]",
        "Retail",
        "Proprietorship",
        "pharmacy",
        "29ABCDE1234F1Z5",
        "ABCDE1234F",
        "DL",
        "FS",
        "TR",
        false,
        false,
        "Ada",
        "MM",
        null,
        false,
        false,
        false,
        false,
        "[]");
  }

  private static Principal principal(
      AccountKind kind,
      UUID pharmacyId,
      boolean disabled,
      String status,
      List<String> permissions,
      List<String> subtypes) {
    return new Principal(
        UUID.randomUUID(), kind, pharmacyId, disabled, false, status, permissions, subtypes);
  }

  private static Principal disabled(Principal principal) {
    return new Principal(
        principal.accountId(),
        principal.kind(),
        principal.pharmacyId(),
        true,
        principal.pharmacyRestricted(),
        principal.verificationStatus(),
        principal.permissions(),
        principal.subtypes());
  }

  private static Form valid() {
    return new Form();
  }

  private static List<DayHours> week(boolean closed) {
    List<DayHours> days = new ArrayList<>();
    for (String day : PharmacyChecks.DAYS) {
      days.add(
          closed
              ? new DayHours(day, true, null, null)
              : new DayHours(day, false, "09:00", "18:00"));
    }
    return days;
  }

  private static List<DayHours> seven(DayHours first) {
    List<DayHours> days = new ArrayList<>();
    days.add(first);
    return days;
  }

  private static List<DayHours> weekClosed(String open, String close) {
    List<DayHours> days = week(true);
    days.set(0, new DayHours("monday", true, open, close));
    return days;
  }

  private static List<DayHours> weekOpen(String open, String close) {
    List<DayHours> days = week(false);
    days.set(0, new DayHours("monday", false, open, close));
    return days;
  }

  private static String hoursJson() {
    StringBuilder builder = new StringBuilder("[");
    for (int i = 0; i < PharmacyChecks.DAYS.size(); i++) {
      if (i > 0) {
        builder.append(',');
      }
      String day = PharmacyChecks.DAYS.get(i);
      if ("sunday".equals(day)) {
        builder.append("{\"day\":\"").append(day).append("\",\"closed\":true}");
      } else {
        builder
            .append("{\"day\":\"")
            .append(day)
            .append("\",\"closed\":false,\"opensAt\":\" 09:00 \",\"closesAt\":\"18:00\"}");
      }
    }
    return builder.append(']').toString();
  }

  private static Licences licences() {
    return new Licences("29ABCDE1234F1Z5", "ABCDE1234F", "DL", "FS", "TR", "Ada");
  }

  private static Preserved preserved(String type) {
    return new Preserved(type, "MM", false, false, false);
  }

  private static ProfileInput profile(List<Extra> extras) {
    ApplicationInput input = valid().build();
    return new ProfileInput(
        input.name(),
        input.tagline(),
        input.email(),
        input.address(),
        input.city(),
        input.state(),
        input.pincode(),
        input.latitude(),
        input.longitude(),
        input.businessTypes(),
        input.industry(),
        input.registrationType(),
        input.gstin(),
        input.gst(),
        input.pan(),
        input.panCard(),
        input.drugLicenceNo(),
        input.drugLicence(),
        input.fssaiNo(),
        input.fssai(),
        input.tradeLicenceNo(),
        input.tradeLicence(),
        input.enableTds(),
        input.enableTcs(),
        input.eInvoicing(),
        input.pharmacistName(),
        input.pharmacistCertificate(),
        null,
        null,
        null,
        extras,
        null);
  }

  private static ProfileInput withoutFiles(ProfileInput input) {
    return new ProfileInput(
        input.name(),
        input.tagline(),
        input.email(),
        input.address(),
        input.city(),
        input.state(),
        input.pincode(),
        input.latitude(),
        input.longitude(),
        input.businessTypes(),
        input.industry(),
        input.registrationType(),
        input.gstin(),
        null,
        input.pan(),
        null,
        input.drugLicenceNo(),
        null,
        input.fssaiNo(),
        null,
        input.tradeLicenceNo(),
        null,
        input.enableTds(),
        input.enableTcs(),
        input.eInvoicing(),
        input.pharmacistName(),
        null,
        null,
        null,
        input.submittedPhone(),
        input.extraDetails(),
        input.openingHours());
  }

  private static ProfileInput withBanner(ProfileInput input, Bytes banner) {
    return new ProfileInput(
        input.name(),
        input.tagline(),
        input.email(),
        input.address(),
        input.city(),
        input.state(),
        input.pincode(),
        input.latitude(),
        input.longitude(),
        input.businessTypes(),
        input.industry(),
        input.registrationType(),
        input.gstin(),
        input.gst(),
        input.pan(),
        input.panCard(),
        input.drugLicenceNo(),
        input.drugLicence(),
        input.fssaiNo(),
        input.fssai(),
        input.tradeLicenceNo(),
        input.tradeLicence(),
        input.enableTds(),
        input.enableTcs(),
        input.eInvoicing(),
        input.pharmacistName(),
        input.pharmacistCertificate(),
        input.logo(),
        banner,
        input.submittedPhone(),
        input.extraDetails(),
        input.openingHours());
  }

  private static ProfileInput renamed(String name) {
    ProfileInput input = profile(List.of());
    return new ProfileInput(
        name,
        input.tagline(),
        input.email(),
        input.address(),
        input.city(),
        input.state(),
        input.pincode(),
        input.latitude(),
        input.longitude(),
        input.businessTypes(),
        input.industry(),
        input.registrationType(),
        input.gstin(),
        input.gst(),
        input.pan(),
        input.panCard(),
        input.drugLicenceNo(),
        input.drugLicence(),
        input.fssaiNo(),
        input.fssai(),
        input.tradeLicenceNo(),
        input.tradeLicence(),
        input.enableTds(),
        input.enableTcs(),
        input.eInvoicing(),
        input.pharmacistName(),
        input.pharmacistCertificate(),
        input.logo(),
        input.banner(),
        input.submittedPhone(),
        input.extraDetails(),
        input.openingHours());
  }

  private static ProfileInput onlyUpload(ProfileInput input, String slot) {
    return new ProfileInput(
        input.name(),
        input.tagline(),
        input.email(),
        input.address(),
        input.city(),
        input.state(),
        input.pincode(),
        input.latitude(),
        input.longitude(),
        input.businessTypes(),
        input.industry(),
        input.registrationType(),
        input.gstin(),
        "gst".equals(slot) ? PNG : null,
        input.pan(),
        "pan".equals(slot) ? PNG : null,
        input.drugLicenceNo(),
        "drug".equals(slot) ? PNG : null,
        input.fssaiNo(),
        "fssai".equals(slot) ? PNG : null,
        input.tradeLicenceNo(),
        "trade".equals(slot) ? PNG : null,
        input.enableTds(),
        input.enableTcs(),
        input.eInvoicing(),
        input.pharmacistName(),
        "certificate".equals(slot) ? PNG : null,
        input.logo(),
        input.banner(),
        input.submittedPhone(),
        input.extraDetails(),
        input.openingHours());
  }

  private static ProfileInput withGst(ProfileInput input, Bytes gst) {
    return new ProfileInput(
        input.name(),
        input.tagline(),
        input.email(),
        input.address(),
        input.city(),
        input.state(),
        input.pincode(),
        input.latitude(),
        input.longitude(),
        input.businessTypes(),
        input.industry(),
        input.registrationType(),
        input.gstin(),
        gst,
        input.pan(),
        input.panCard(),
        input.drugLicenceNo(),
        input.drugLicence(),
        input.fssaiNo(),
        input.fssai(),
        input.tradeLicenceNo(),
        input.tradeLicence(),
        input.enableTds(),
        input.enableTcs(),
        input.eInvoicing(),
        input.pharmacistName(),
        input.pharmacistCertificate(),
        input.logo(),
        input.banner(),
        input.submittedPhone(),
        input.extraDetails(),
        input.openingHours());
  }

  private static InvoiceForm invoice() {
    return new InvoiceForm();
  }

  private static final class Form {
    private String name = "Care";
    private String tagline = "hi";
    private String email = "a@b.co";
    private String address = "Road";
    private String city = "Bengaluru";
    private String state = "Karnataka";
    private String pincode = "560001";
    private Double latitude = 12.9;
    private Double longitude = 77.5;
    private List<String> businessTypes = List.of("Retail Pharmacy");
    private String industry = "Retail";
    private String registrationType = "Proprietorship";
    private String pharmacyType = "pharmacy";
    private String gstin = "29ABCDE1234F1Z5";
    private Bytes gst = PDF;
    private String pan = "ABCDE1234F";
    private Bytes panCard = PDF;
    private String drugLicenceNo = "DL";
    private Bytes drugLicence = PDF;
    private String fssaiNo = "FS";
    private Bytes fssai = PDF;
    private String tradeLicenceNo = "TR";
    private Bytes tradeLicence = PDF;
    private String pharmacistName = "Ada";
    private Bytes pharmacistCertificate = PDF;
    private String invoicePrefix = "MM";
    private Bytes signature = PNG;
    private String terms = "pay";
    private Boolean lowStockAlerts = true;
    private Bytes logo = null;
    private String phone = null;
    private List<DayHours> opening = null;

    Form name(String value) {
      name = value;
      return this;
    }

    Form tagline(String value) {
      tagline = value;
      return this;
    }

    Form email(String value) {
      email = value;
      return this;
    }

    Form address(String value) {
      address = value;
      return this;
    }

    Form city(String value) {
      city = value;
      return this;
    }

    Form state(String value) {
      state = value;
      return this;
    }

    Form pincode(String value) {
      pincode = value;
      return this;
    }

    Form latitude(Double value) {
      latitude = value;
      return this;
    }

    Form longitude(Double value) {
      longitude = value;
      return this;
    }

    Form businessTypes(List<String> value) {
      businessTypes = value;
      return this;
    }

    Form registrationType(String value) {
      registrationType = value;
      return this;
    }

    Form pharmacyType(String value) {
      pharmacyType = value;
      return this;
    }

    Form industry(String value) {
      industry = value;
      return this;
    }

    Form gstin(String value) {
      gstin = value;
      return this;
    }

    Form gst(Bytes value) {
      gst = value;
      return this;
    }

    Form pan(String value) {
      pan = value;
      return this;
    }

    Form panCard(Bytes value) {
      panCard = value;
      return this;
    }

    Form drugLicenceNo(String value) {
      drugLicenceNo = value;
      return this;
    }

    Form drugLicence(Bytes value) {
      drugLicence = value;
      return this;
    }

    Form fssaiNo(String value) {
      fssaiNo = value;
      return this;
    }

    Form tradeLicenceNo(String value) {
      tradeLicenceNo = value;
      return this;
    }

    Form pharmacistName(String value) {
      pharmacistName = value;
      return this;
    }

    Form pharmacistCertificate(Bytes value) {
      pharmacistCertificate = value;
      return this;
    }

    Form invoicePrefix(String value) {
      invoicePrefix = value;
      return this;
    }

    Form signature(Bytes value) {
      signature = value;
      return this;
    }

    Form terms(String value) {
      terms = value;
      return this;
    }

    Form lowStockAlerts(Boolean value) {
      lowStockAlerts = value;
      return this;
    }

    Form logo(Bytes value) {
      logo = value;
      return this;
    }

    Form phone(String value) {
      phone = value;
      return this;
    }

    Form opening(List<DayHours> value) {
      opening = value;
      return this;
    }

    Form storedSlotsWorkaround() {
      return this;
    }

    ApplicationInput build() {
      return new ApplicationInput(
          name,
          tagline,
          email,
          address,
          city,
          state,
          pincode,
          latitude,
          longitude,
          businessTypes,
          industry,
          registrationType,
          pharmacyType,
          gstin,
          gst,
          pan,
          panCard,
          drugLicenceNo,
          drugLicence,
          fssaiNo,
          fssai,
          tradeLicenceNo,
          tradeLicence,
          false,
          false,
          pharmacistName,
          pharmacistCertificate,
          invoicePrefix,
          signature,
          terms,
          false,
          false,
          false,
          false,
          lowStockAlerts,
          logo,
          phone,
          opening);
    }
  }

  private static final class InvoiceForm {
    private String template = "classic";
    private String accent = "#112233";
    private String title = "TAX";
    private String prefix = "MM";
    private String signatory = "Sign";
    private String bankLine = "";
    private Boolean showLogo = true;
    private Boolean showStamp = false;
    private Boolean showBank = false;
    private String terms = "";
    private Bytes logo = null;
    private Bytes signature = PNG;

    InvoiceForm template(String value) {
      template = value;
      return this;
    }

    InvoiceForm accent(String value) {
      accent = value;
      return this;
    }

    InvoiceForm title(String value) {
      title = value;
      return this;
    }

    InvoiceForm prefix(String value) {
      prefix = value;
      return this;
    }

    InvoiceForm signatory(String value) {
      signatory = value;
      return this;
    }

    InvoiceForm bankLine(String value) {
      bankLine = value;
      return this;
    }

    InvoiceForm showLogo(Boolean value) {
      showLogo = value;
      return this;
    }

    InvoiceForm showStamp(Boolean value) {
      showStamp = value;
      return this;
    }

    InvoiceForm showBank(Boolean value) {
      showBank = value;
      return this;
    }

    InvoiceForm terms(String value) {
      terms = value;
      return this;
    }

    InvoiceForm logo(Bytes value) {
      logo = value;
      return this;
    }

    InvoiceForm signature(Bytes value) {
      signature = value;
      return this;
    }

    InvoiceInput build() {
      return new InvoiceInput(
          template, accent, title, prefix, signatory, bankLine, showBank, terms, showLogo,
          showStamp, logo, signature);
    }
  }

  @Test
  void staffCsvQuotesNames() {
    assertThat(StaffRules.csv(List.of())).isEqualTo("name,phone,access,status,pin\n");
    assertThat(
            StaffRules.csv(
                List.of(
                    new StaffRules.StaffCsvRow("A\"da", "9876543210", "2 permissions", false, true),
                    new StaffRules.StaffCsvRow(null, null, null, true, false))))
        .contains("\"A\"\"da\"")
        .contains("active")
        .contains("disabled")
        .contains("missing");
  }
}
