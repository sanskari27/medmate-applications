package in.medmate.pharmacy.domain.riders;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.domain.riders.RiderOnboarding.Draft;
import in.medmate.pharmacy.domain.riders.RiderRules.Fix;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RiderEntityTest {

  private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

  @Test
  void jpaConstructors() throws Exception {
    for (Class<?> type :
        List.of(
            RiderProfile.class,
            RiderDocument.class,
            RiderPhoto.class,
            RiderLocation.class,
            RiderWorkRates.class,
            RiderBankChange.class,
            RiderBonusStage.class,
            RiderWallet.class,
            RiderWalletEntry.class,
            RiderCashout.class)) {
      var constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      assertThat(constructor.newInstance()).isNotNull();
    }
  }

  @Test
  void profileDocumentPhotoAndLocation() {
    UUID id = UUID.randomUUID();
    RiderProfile profile = RiderProfile.open(id, NOW);
    profile.apply(draft("incomplete", false), NOW);
    assertThat(profile.getName()).isEqualTo("Asha");
    assertThat(profile.getReviewComment()).isNull();
    assertThat(profile.isOnline()).isFalse();
    profile.setOnline(true);
    profile.apply(draft("pending", true), NOW);
    assertThat(profile.getVerificationStatus()).isEqualTo("pending");
    assertThat(profile.getSubmittedAt()).isEqualTo(NOW);
    assertThat(profile.isPoliceConsent()).isTrue();
    assertThat(profile.isPayoutAccepted()).isTrue();
    assertThat(profile.getPartnerType()).isEqualTo("DELIVERY_PARTNER");
    assertThat(profile.getWhatsappNumber()).isEqualTo("+919800000000");
    assertThat(profile.getEmail()).isEqualTo("asha@example.com");
    assertThat(profile.getAadhaarNumber()).isEqualTo("123412341234");
    assertThat(profile.getPanNumber()).isEqualTo("ABCDE1234F");
    assertThat(profile.getDrivingLicenceNumber()).isEqualTo("DL12345");
    assertThat(profile.getRegistrationCertificateNumber()).isEqualTo("RC12345");
    assertThat(profile.getDateOfBirth()).isEqualTo(LocalDate.of(1990, 1, 1));
    assertThat(profile.getEmergencyPhone()).isEqualTo("+919800000001");
    assertThat(profile.getReferralCode()).isEqualTo("ASHA");
    assertThat(profile.getPayoutKind()).isEqualTo("upi");
    assertThat(profile.getAccountHolder()).isNull();
    assertThat(profile.getAccountNumber()).isNull();
    assertThat(profile.getIfsc()).isNull();
    assertThat(profile.getUpiId()).isEqualTo("asha@ok");
    profile.review("approved", null, id, NOW, false);
    assertThat(profile.isOnline()).isTrue();
    assertThat(profile.getReviewerId()).isEqualTo(id);
    assertThat(profile.getReviewedAt()).isEqualTo(NOW);
    profile.review("rejected", "no", id, NOW, true);
    assertThat(profile.isOnline()).isFalse();
    assertThat(profile.state(1, true, false, false, false, false).photos()).isEqualTo(1);
    RiderDocument document = RiderDocument.create(id, "pan", "old", "image/jpeg", "old.jpg");
    document.replace("new", "image/png", "new.png");
    assertThat(document.getSlot()).isEqualTo("pan");
    assertThat(document.getObjectKey()).isEqualTo("new");
    assertThat(document.getContentType()).isEqualTo("image/png");
    assertThat(document.getFileName()).isEqualTo("new.png");
    RiderPhoto photo = RiderPhoto.create(id, id, "photo", "image/jpeg", 12.5, 77.5, NOW);
    assertThat(photo.getId()).isEqualTo(id);
    assertThat(photo.getLatitude()).isEqualTo(12.5);
    assertThat(photo.getLongitude()).isEqualTo(77.5);
    assertThat(photo.getObjectKey()).isEqualTo("photo");
    assertThat(photo.getContentType()).isEqualTo("image/jpeg");
    RiderLocation location = RiderLocation.open(id, new Fix(1, 2, 3.0, null, null), NOW);
    location.record(new Fix(4, 5, null, 1.0, 2.0), NOW.plusSeconds(5));
    assertThat(location.getRecordedAt()).isEqualTo(NOW.plusSeconds(5));
  }

  @Test
  void walletRatesAndCashout() {
    UUID id = UUID.randomUUID();
    RiderWorkRates rates = RiderWorkRates.open(NOW);
    rates.replace(20, null, NOW);
    assertThat(rates.getPerOrderRupees()).isEqualTo(20);
    assertThat(rates.getPerKmRupees()).isNull();
    RiderBonusStage stage = RiderBonusStage.create(5, 50);
    assertThat(stage.getOrderCount()).isEqualTo(5);
    assertThat(stage.getBonusRupees()).isEqualTo(50);
    RiderWallet wallet = RiderWallet.open(id, NOW);
    wallet.add(20, NOW);
    assertThat(wallet.getAccountId()).isEqualTo(id);
    assertThat(wallet.getBalance()).isEqualTo(20);
    RiderWalletEntry earn = RiderWalletEntry.earn(id, id, 20, NOW);
    assertThat(earn.getKind()).isEqualTo("earn");
    assertThat(earn.getAmount()).isEqualTo(20);
    assertThat(earn.getOrderId()).isEqualTo(id);
    assertThat(earn.getCashoutId()).isNull();
    assertThat(earn.getId()).isNotNull();
    assertThat(earn.getCreatedAt()).isEqualTo(NOW);
    RiderCashout cashout =
        RiderCashout.request(
            id, 20, new RiderBank("bank", "Asha", "123456789", "HDFC0001234", null), null, NOW);
    assertThat(cashout.wasPaid()).isFalse();
    cashout.send(id, NOW);
    cashout.pay(id, "UTR 1", LocalDate.of(2026, 12, 24), NOW);
    assertThat(cashout.getStatus()).isEqualTo("paid");
    assertThat(cashout.wasPaid()).isTrue();
    assertThat(cashout.getAmount()).isEqualTo(20);
    assertThat(cashout.getPayoutKind()).isEqualTo("bank");
    assertThat(cashout.getAccountHolder()).isEqualTo("Asha");
    assertThat(cashout.getAccountNumber()).isEqualTo("123456789");
    assertThat(cashout.getIfsc()).isEqualTo("HDFC0001234");
    assertThat(cashout.getUpiId()).isNull();
    assertThat(cashout.getCreatedAt()).isEqualTo(NOW);
    RiderWalletEntry out = RiderWalletEntry.cashout(id, cashout.getId(), -20, NOW);
    assertThat(out.getCashoutId()).isEqualTo(cashout.getId());
    assertThat(out.getOrderId()).isNull();
  }

  private static Draft draft(String status, boolean submitted) {
    return new Draft(
        "DELIVERY_PARTNER",
        "Asha",
        "+919800000000",
        "asha@example.com",
        "123412341234",
        "ABCDE1234F",
        "DL12345",
        "RC12345",
        LocalDate.of(1990, 1, 1),
        "+919800000001",
        "ASHA",
        true,
        "upi",
        null,
        null,
        null,
        "asha@ok",
        true,
        status,
        submitted,
        List.of(),
        List.of());
  }
}
