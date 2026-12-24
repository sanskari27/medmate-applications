package in.medmate.pharmacy.domain.riders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.riders.RiderOnboarding.Draft;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Input;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.Named;
import in.medmate.pharmacy.domain.riders.RiderOnboarding.State;
import in.medmate.pharmacy.domain.riders.RiderRules.Conflict;
import in.medmate.pharmacy.domain.riders.RiderRules.Invalid;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RiderOnboardingTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

  @Test
  void constructsAndNamesFiles() {
    assertThat(new RiderOnboarding()).isNotNull();
    assertThat(RiderOnboarding.fileName(null, "aadhaar")).isEqualTo("aadhaar");
    assertThat(RiderOnboarding.fileName("  ", "aadhaar")).isEqualTo("aadhaar");
    assertThat(RiderOnboarding.fileName("dir/card.pdf", "aadhaar")).isEqualTo("card.pdf");
    assertThat(RiderOnboarding.fileName("dir\\card.pdf", "aadhaar")).isEqualTo("card.pdf");
    assertThat(RiderOnboarding.fileName("dir/", "aadhaar")).isEqualTo("aadhaar");
    assertThat(RiderOnboarding.fileName("plain.pdf", "aadhaar")).isEqualTo("plain.pdf");
    assertThat(RiderOnboarding.fileName("a".repeat(121), "aadhaar")).hasSize(120);
    assertThat(RiderOnboarding.sniff(jpeg(), false)).isEqualTo("image/jpeg");
    assertThat(RiderOnboarding.sniff(png(), true)).isEqualTo("image/png");
    assertThat(RiderOnboarding.sniff(pdf(), false)).isEqualTo("application/pdf");
    assertThatThrownBy(() -> RiderOnboarding.sniff(null, false)).isInstanceOf(Invalid.class);
    assertThatThrownBy(() -> RiderOnboarding.sniff(new byte[0], false)).isInstanceOf(Invalid.class);
    byte[] huge = new byte[RiderRules.MAX_BYTES + 1];
    huge[0] = (byte) 0xff;
    huge[1] = (byte) 0xd8;
    huge[2] = (byte) 0xff;
    assertThatThrownBy(() -> RiderOnboarding.sniff(huge, false))
        .hasMessage(RiderOnboarding.FILE_LARGE);
    assertThatThrownBy(() -> RiderOnboarding.sniff(pdf(), true))
        .hasMessage(RiderOnboarding.FILE_TYPE);
    assertThatThrownBy(() -> RiderOnboarding.sniff(new byte[] {1, 2, 3, 4}, false))
        .hasMessage(RiderOnboarding.FILE_TYPE);
    assertThatThrownBy(() -> RiderOnboarding.sniff(new byte[] {1, 2}, false))
        .isInstanceOf(Invalid.class);
    flip(jpeg(), 3);
    flip(png(), 8);
    flip(pdf(), 4);
  }

  @Test
  void omittedFieldsStayAndACompleteSaveIsPending() {
    Draft kept = RiderOnboarding.prepare(blank(), new Input(null, null, null, null, null), TODAY);
    assertThat(kept.status()).isEqualTo("incomplete");
    assertThat(kept.name()).isNull();
    assertThat(kept.photos()).isEmpty();
    Draft pending = RiderOnboarding.prepare(blank(), complete(), TODAY);
    assertThat(pending.status()).isEqualTo("pending");
    assertThat(pending.submitted()).isTrue();
    assertThat(pending.partnerType()).isEqualTo("DELIVERY_PARTNER");
    assertThat(pending.whatsapp()).isEqualTo("+919876543210");
    assertThat(pending.aadhaar()).isEqualTo("123412341234");
    assertThat(pending.pan()).isEqualTo("ABCDE1234F");
    assertThat(pending.referral()).isNull();
    assertThat(pending.payoutKind()).isEqualTo("upi");
    assertThat(pending.holder()).isNull();
    assertThat(pending.documents()).hasSize(5);
    assertThat(pending.photos()).hasSize(1);
    Draft bank = RiderOnboarding.prepare(blank(), bank(), TODAY);
    assertThat(bank.payoutKind()).isEqualTo("bank");
    assertThat(bank.upi()).isNull();
    assertThat(bank.ifsc()).isEqualTo("HDFC0001234");
    State stored =
        state(
            "pending",
            true,
            true,
            true,
            true,
            true,
            1,
            "upi",
            null,
            null,
            null,
            "asha@okaxis",
            true);
    Draft same = RiderOnboarding.prepare(filled(stored), text(), TODAY);
    assertThat(same.status()).isEqualTo("pending");
    assertThat(same.submitted()).isFalse();
  }

  @Test
  void rejectedBecomesPendingOnlyWhenCompleteAndPayoutWasSent() {
    State rejected =
        filled(
            state(
                "rejected",
                true,
                true,
                true,
                true,
                true,
                1,
                "upi",
                null,
                null,
                null,
                "asha@okaxis",
                true));
    Draft again = RiderOnboarding.prepare(rejected, text("payoutAccepted", "true"), TODAY);
    assertThat(again.status()).isEqualTo("pending");
    Draft held = RiderOnboarding.prepare(rejected, text("name", "Asha Rao"), TODAY);
    assertThat(held.status()).isEqualTo("rejected");
    State partial =
        filled(
            state(
                "rejected",
                false,
                false,
                false,
                false,
                false,
                0,
                null,
                null,
                null,
                null,
                null,
                false));
    Draft still = RiderOnboarding.prepare(partial, text("payoutAccepted", "true"), TODAY);
    assertThat(still.status()).isEqualTo("rejected");
    State approved =
        filled(
            state(
                "approved",
                true,
                true,
                true,
                true,
                true,
                1,
                "upi",
                null,
                null,
                null,
                "asha@okaxis",
                true));
    assertThat(RiderOnboarding.prepare(approved, text("email", "asha@example.com"), TODAY).status())
        .isEqualTo("approved");
  }

  @Test
  void fieldRulesFailOneAtATime() {
    fails(text("partnerType", " "), RiderOnboarding.PARTNER);
    fails(text("partnerType", "courier"), RiderOnboarding.PARTNER);
    fails(text("name", " "), RiderOnboarding.NAME_REQUIRED);
    fails(text("name", "n".repeat(121)), RiderOnboarding.NAME_LONG);
    fails(text("whatsappNumber", " "), RiderOnboarding.WHATSAPP_REQUIRED);
    fails(text("whatsappNumber", "123"), RiderOnboarding.WHATSAPP_INVALID);
    fails(text("email", " "), RiderOnboarding.EMAIL_REQUIRED);
    fails(text("email", "asha"), RiderOnboarding.EMAIL_INVALID);
    fails(text("email", "a".repeat(251) + "@b.c"), RiderOnboarding.EMAIL_INVALID);
    fails(text("aadhaarNumber", " "), RiderOnboarding.AADHAAR_REQUIRED);
    fails(text("aadhaarNumber", "123"), RiderOnboarding.AADHAAR_INVALID);
    fails(text("panNumber", " "), RiderOnboarding.PAN_REQUIRED);
    fails(text("panNumber", "abc"), RiderOnboarding.PAN_INVALID);
    fails(text("drivingLicenceNumber", " "), "Driving licence number is required");
    fails(text("drivingLicenceNumber", "12"), "Driving licence number is not valid");
    fails(
        text("registrationCertificateNumber", " "), "Registration certificate number is required");
    fails(
        text("registrationCertificateNumber", "bad value"),
        "Registration certificate number is not valid");
    fails(text("dateOfBirth", " "), RiderOnboarding.DOB_REQUIRED);
    fails(text("dateOfBirth", "13-12-1990"), RiderOnboarding.DOB_INVALID);
    fails(text("dateOfBirth", "2026-12-14"), RiderOnboarding.DOB_INVALID);
    fails(text("dateOfBirth", "2010-01-01"), RiderOnboarding.DOB_AGE);
    assertThat(
            RiderOnboarding.prepare(blank(), text("partnerType", "medmate_employee"), TODAY)
                .partnerType())
        .isEqualTo("MEDMATE_EMPLOYEE");
    fails(
        text("payoutKind", "bank", "accountHolder", "Asha Rao", "accountNumber", "123456789"),
        RiderOnboarding.IFSC_INVALID);
    Draft adult = RiderOnboarding.prepare(blank(), text("dateOfBirth", "13/12/2008"), TODAY);
    assertThat(adult.dateOfBirth()).isEqualTo(LocalDate.of(2008, 12, 13));
    Draft older = RiderOnboarding.prepare(blank(), text("dateOfBirth", "1990-01-01"), TODAY);
    assertThat(older.dateOfBirth()).isEqualTo(LocalDate.of(1990, 1, 1));
    fails(text("emergencyPhone", " "), RiderOnboarding.EMERGENCY_REQUIRED);
    fails(text("emergencyPhone", "12345"), RiderOnboarding.EMERGENCY_INVALID);
    fails(text("referralCode", "no"), RiderOnboarding.REFERRAL);
    Draft code = RiderOnboarding.prepare(blank(), text("referralCode", "asha1"), TODAY);
    assertThat(code.referral()).isEqualTo("ASHA1");
    fails(text("policeConsent", "yes"), RiderOnboarding.POLICE);
    assertThat(
            RiderOnboarding.prepare(blank(), text("policeConsent", "FALSE"), TODAY).policeConsent())
        .isFalse();
    fails(text("payoutAccepted", "yes"), RiderOnboarding.PAYOUT_CONFIRM);
    fails(text("payoutKind", " "), RiderOnboarding.PAYOUT_KIND);
    fails(text("payoutKind", "cash"), RiderOnboarding.PAYOUT_KIND);
    fails(text("payoutKind", "bank"), RiderOnboarding.HOLDER_REQUIRED);
    fails(text("payoutKind", "bank", "accountHolder", " "), RiderOnboarding.HOLDER_REQUIRED);
    fails(text("payoutKind", "bank", "accountHolder", "1Asha"), RiderOnboarding.HOLDER_INVALID);
    fails(text("payoutKind", "bank", "accountHolder", "Asha Rao"), RiderOnboarding.ACCOUNT_INVALID);
    fails(
        text(
            "payoutKind",
            "bank",
            "accountHolder",
            "Asha Rao",
            "accountNumber",
            "123456789",
            "ifsc",
            "bad"),
        RiderOnboarding.IFSC_INVALID);
    fails(text("payoutKind", "upi"), RiderOnboarding.UPI_INVALID);
    fails(text("accountHolder", "A"), RiderOnboarding.HOLDER_INVALID);
    fails(text("accountNumber", "12"), RiderOnboarding.ACCOUNT_INVALID);
    fails(text("ifsc", "abcd012345"), RiderOnboarding.IFSC_INVALID);
    fails(text("upiId", "not-upi"), RiderOnboarding.UPI_INVALID);
    Draft holder = RiderOnboarding.prepare(blank(), text("accountHolder", "Asha Rao"), TODAY);
    assertThat(holder.holder()).isEqualTo("Asha Rao");
  }

  @Test
  void completenessStopsWhenTheNextPieceIsMissing() {
    assertThat(
            prepare(
                    piece(
                        null,
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        pan(),
                        true,
                        true,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha", null, date(), phone(), aadhaar(), pan(), true, true, false, false,
                        false, false, false, 0))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        null,
                        phone(),
                        aadhaar(),
                        pan(),
                        true,
                        true,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        null,
                        aadhaar(),
                        pan(),
                        true,
                        true,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        null,
                        pan(),
                        true,
                        true,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        null,
                        true,
                        true,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        " ",
                        pan(),
                        true,
                        true,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        pan(),
                        false,
                        true,
                        true,
                        true,
                        true,
                        true,
                        true,
                        1))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        pan(),
                        true,
                        false,
                        true,
                        true,
                        true,
                        true,
                        true,
                        1))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        pan(),
                        true,
                        true,
                        true,
                        false,
                        false,
                        false,
                        false,
                        1))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        pan(),
                        true,
                        true,
                        true,
                        true,
                        false,
                        false,
                        false,
                        1))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        pan(),
                        true,
                        true,
                        true,
                        true,
                        true,
                        false,
                        false,
                        1))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        pan(),
                        true,
                        true,
                        true,
                        true,
                        true,
                        true,
                        false,
                        1))
                .status())
        .isEqualTo("incomplete");
    assertThat(
            prepare(
                    piece(
                        "Asha",
                        "asha@example.com",
                        date(),
                        phone(),
                        aadhaar(),
                        pan(),
                        true,
                        true,
                        true,
                        true,
                        true,
                        true,
                        true,
                        0))
                .status())
        .isEqualTo("incomplete");
    State noStatus =
        piece(
            "Asha", null, null, null, null, null, false, false, false, false, false, false, false,
            0);
    noStatus =
        new State(
            null,
            noStatus.partnerType(),
            noStatus.name(),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            false,
            null,
            null,
            null,
            null,
            null,
            false,
            false,
            false,
            false,
            false,
            false,
            0);
    assertThat(prepare(noStatus).status()).isEqualTo("incomplete");
    State pending =
        piece(
            "Asha", null, null, null, null, null, false, false, false, false, false, false, false,
            0);
    pending =
        new State(
            "pending", null, "Asha", null, null, null, null, null, null, null, null, null, false,
            null, null, null, null, null, false, false, false, false, false, false, 0);
    assertThat(prepare(pending, text("panNumber", "ABCDE1234F")).pan()).isEqualTo("ABCDE1234F");
    assertThat(prepare(pending, text("drivingLicenceNumber", "DL12345")).licence())
        .isEqualTo("DL12345");
    assertThat(prepare(pending, text("registrationCertificateNumber", "RC12345")).registration())
        .isEqualTo("RC12345");
    assertThat(prepare(pending, doc("pan", jpeg())).documents()).hasSize(1);
    assertThat(prepare(pending, doc("driving_licence", jpeg())).documents()).hasSize(1);
    assertThat(prepare(pending, doc("registration_certificate", jpeg())).documents()).hasSize(1);
    assertThat(prepare(pending, doc("insurance", jpeg())).documents()).hasSize(1);
    assertThat(prepare(pending, photo(jpeg(), "1", "2")).photos()).hasSize(1);
    assertThat(prepare(pending, new Input(Map.of(), Map.of(), null, null, null)).status())
        .isEqualTo("pending");
    assertThat(
            prepare(
                    blank(),
                    new Input(
                        Map.of(),
                        Map.of("pan", new Named("x", null)),
                        List.of(),
                        List.of(),
                        List.of()))
                .documents())
        .isEmpty();
    assertThatThrownBy(
            () ->
                prepare(
                    blank(),
                    new Input(
                        Map.of(),
                        Map.of(),
                        List.of(named(jpeg())),
                        java.util.Arrays.asList((String) null),
                        List.of("0"))))
        .isInstanceOf(Invalid.class);
    assertThatThrownBy(
            () ->
                prepare(blank(), new Input(Map.of(), Map.of(), List.of(), List.of(), List.of("1"))))
        .isInstanceOf(Invalid.class);
    assertThat(prepare(blank(), text("accountNumber", "123456789")).accountNumber())
        .isEqualTo("123456789");
    assertThat(prepare(blank(), text("ifsc", "HDFC0001234")).ifsc()).isEqualTo("HDFC0001234");
    assertThat(prepare(blank(), text("upiId", "asha@okaxis")).upi()).isEqualTo("asha@okaxis");
  }

  @Test
  void aRejectedRiderCanReplaceEverything() {
    State rejected =
        filled(
            state(
                "rejected", true, true, true, true, true, 2, null, null, null, null, null, false));
    assertThat(prepare(rejected, text("aadhaarNumber", "123412341234")).aadhaar())
        .isEqualTo("123412341234");
    assertThat(prepare(rejected, doc("aadhaar", jpeg())).documents()).hasSize(1);
  }

  @Test
  void locksAndPhotos() {
    State pending =
        filled(
            state(
                "pending", true, false, false, false, false, 0, null, null, null, null, null,
                false));
    conflict(pending, text("aadhaarNumber", "123412341234"), RiderOnboarding.AADHAAR_LOCK);
    State openAadhaar =
        filled(
            state(
                "pending", false, false, false, false, false, 0, null, null, null, null, null,
                false));
    openAadhaar =
        new State(
            "pending",
            null,
            "Asha",
            null,
            null,
            null,
            "ABCDE1234F",
            "DL12345",
            "RC12345",
            null,
            null,
            null,
            false,
            null,
            null,
            null,
            null,
            null,
            false,
            false,
            false,
            false,
            false,
            false,
            0);
    conflict(openAadhaar, text("panNumber", "ABCDE1234F"), RiderOnboarding.PAN_LOCK);
    conflict(openAadhaar, text("drivingLicenceNumber", "DL99999"), RiderOnboarding.LICENCE_LOCK);
    conflict(
        openAadhaar,
        text("registrationCertificateNumber", "RC99999"),
        RiderOnboarding.REGISTRATION_LOCK);
    Draft added =
        RiderOnboarding.prepare(openAadhaar, text("aadhaarNumber", "1234 1234 1234"), TODAY);
    assertThat(added.aadhaar()).isEqualTo("123412341234");
    State withDoc =
        state("pending", true, false, false, false, false, 0, null, null, null, null, null, false);
    conflict(withDoc, doc("aadhaar", jpeg()), RiderOnboarding.DOCUMENT_LOCK);
    State withPhotos =
        state("pending", false, false, false, false, false, 2, null, null, null, null, null, false);
    conflict(withPhotos, photo(jpeg(), "1", "2"), RiderOnboarding.PHOTO_LOCK);
    conflict(
        withPhotos,
        new Input(Map.of(), Map.of(), List.of(), List.of("1"), List.of()),
        RiderOnboarding.PHOTO_LOCK);
    conflict(
        withPhotos,
        new Input(Map.of(), Map.of(), List.of(), List.of(), List.of("1")),
        RiderOnboarding.PHOTO_LOCK);
    fails(
        new Input(Map.of(), Map.of(), List.of(), List.of("1"), List.of()),
        RiderOnboarding.PHOTO_MATCH);
    fails(
        new Input(Map.of(), Map.of(), List.of(named(jpeg())), List.of("1"), List.of()),
        RiderOnboarding.PHOTO_MATCH);
    fails(
        new Input(Map.of(), Map.of(), List.of(named(jpeg())), List.of(), List.of("1")),
        RiderOnboarding.PHOTO_MATCH);
    fails(photo(jpeg(), "nope", "0"), RiderOnboarding.PHOTO_LOCATION);
    fails(photo(jpeg(), "1", "nope"), RiderOnboarding.PHOTO_LOCATION);
    fails(photo(jpeg(), "-91", "0"), RiderOnboarding.PHOTO_LOCATION);
    fails(photo(jpeg(), "91", "0"), RiderOnboarding.PHOTO_LOCATION);
    fails(photo(jpeg(), "0", "-181"), RiderOnboarding.PHOTO_LOCATION);
    fails(photo(jpeg(), "0", "181"), RiderOnboarding.PHOTO_LOCATION);
    fails(photo(jpeg(), " ", "0"), RiderOnboarding.PHOTO_LOCATION);
    fails(photo(pdf(), "0", "0"), RiderOnboarding.FILE_TYPE);
    Draft skipped = RiderOnboarding.prepare(blank(), photo(new byte[0], "0", "0"), TODAY);
    assertThat(skipped.photos()).isEmpty();
    fails(photos(6), RiderOnboarding.PHOTOS_COUNT);
    fails(doc("aadhaar", new byte[] {1, 2, 3, 4}), RiderOnboarding.FILE_TYPE);
    State tooMany =
        filled(
            state(
                "incomplete",
                true,
                true,
                true,
                true,
                true,
                6,
                "upi",
                null,
                null,
                null,
                "asha@okaxis",
                true));
    assertThat(RiderOnboarding.prepare(tooMany, text(), TODAY).status()).isEqualTo("incomplete");
    State bankGap =
        filled(
            state(
                "incomplete",
                true,
                true,
                true,
                true,
                true,
                1,
                "bank",
                null,
                "123456789",
                "HDFC0001234",
                null,
                true));
    assertThat(RiderOnboarding.prepare(bankGap, text(), TODAY).status()).isEqualTo("incomplete");
    State numberGap =
        filled(
            state(
                "incomplete",
                true,
                true,
                true,
                true,
                true,
                1,
                "bank",
                "Asha Rao",
                null,
                "HDFC0001234",
                null,
                true));
    assertThat(RiderOnboarding.prepare(numberGap, text(), TODAY).status()).isEqualTo("incomplete");
    State ifscGap =
        filled(
            state(
                "incomplete",
                true,
                true,
                true,
                true,
                true,
                1,
                "bank",
                "Asha Rao",
                "123456789",
                null,
                null,
                true));
    assertThat(RiderOnboarding.prepare(ifscGap, text(), TODAY).status()).isEqualTo("incomplete");
    State upiGap =
        filled(
            state(
                "incomplete",
                true,
                true,
                true,
                true,
                true,
                1,
                "upi",
                null,
                null,
                null,
                null,
                true));
    assertThat(RiderOnboarding.prepare(upiGap, text(), TODAY).status()).isEqualTo("incomplete");
    State noKind =
        filled(
            state(
                "incomplete",
                true,
                true,
                true,
                true,
                true,
                1,
                null,
                null,
                null,
                null,
                "asha@okaxis",
                true));
    assertThat(RiderOnboarding.prepare(noKind, text(), TODAY).status()).isEqualTo("incomplete");
  }

  @Test
  void bankDetailsOfAPharmacyFollowTheSameRules() {
    assertThatThrownBy(() -> RiderOnboarding.bank(null, "Asha", "123456789012", "HDFC0001234"))
        .isInstanceOf(RiderRules.Invalid.class);
    assertThat(RiderOnboarding.bank("bank", "Asha", "123456789012", "HDFC0001234").number())
        .isEqualTo("123456789012");
    assertThat(RiderOnboarding.bank("upi", null, "asha@okaxis", null).number())
        .isEqualTo("asha@okaxis");
  }

  private static Draft prepare(State state) {
    return prepare(state, text());
  }

  private static Draft prepare(State state, Input input) {
    return RiderOnboarding.prepare(state, input, TODAY);
  }

  private static State piece(
      String name,
      String email,
      LocalDate dob,
      String emergency,
      String aadhaar,
      String pan,
      boolean police,
      boolean accepted,
      boolean aadhaarDoc,
      boolean panDoc,
      boolean licenceDoc,
      boolean registrationDoc,
      boolean insuranceDoc,
      int photos) {
    return new State(
        "incomplete",
        null,
        name,
        null,
        email,
        aadhaar,
        pan,
        null,
        null,
        dob,
        emergency,
        null,
        police,
        "upi",
        null,
        null,
        null,
        "asha@okaxis",
        accepted,
        aadhaarDoc,
        panDoc,
        licenceDoc,
        registrationDoc,
        insuranceDoc,
        photos);
  }

  private static LocalDate date() {
    return LocalDate.of(1990, 1, 1);
  }

  private static String phone() {
    return "+919876543210";
  }

  private static String aadhaar() {
    return "123412341234";
  }

  private static String pan() {
    return "ABCDE1234F";
  }

  private static void fails(Input input, String message) {
    assertThatThrownBy(() -> RiderOnboarding.prepare(blank(), input, TODAY))
        .isInstanceOf(Invalid.class)
        .hasMessage(message);
  }

  private static void conflict(State state, Input input, String message) {
    assertThatThrownBy(() -> RiderOnboarding.prepare(state, input, TODAY))
        .isInstanceOf(Conflict.class)
        .hasMessage(message);
  }

  private static void flip(byte[] good, int width) {
    assertThatThrownBy(() -> RiderOnboarding.sniff(new byte[width - 1], false))
        .isInstanceOf(Invalid.class);
    for (int i = 0; i < width; i++) {
      byte[] copy = good.clone();
      copy[i] = 0;
      assertThatThrownBy(() -> RiderOnboarding.sniff(copy, false)).isInstanceOf(Invalid.class);
    }
  }

  private static State blank() {
    return state(
        "incomplete", false, false, false, false, false, 0, null, null, null, null, null, false);
  }

  private static State filled(State flags) {
    return new State(
        flags.status(),
        "DELIVERY_PARTNER",
        "Asha Rao",
        "+919876543210",
        "asha@example.com",
        "123412341234",
        "ABCDE1234F",
        "DL12345",
        "RC12345",
        LocalDate.of(1990, 1, 1),
        "+919876543211",
        null,
        true,
        flags.payoutKind(),
        flags.holder(),
        flags.accountNumber(),
        flags.ifsc(),
        flags.upi(),
        flags.payoutAccepted(),
        flags.aadhaarDocument(),
        flags.panDocument(),
        flags.licenceDocument(),
        flags.registrationDocument(),
        flags.insuranceDocument(),
        flags.photos());
  }

  private static State state(
      String status,
      boolean aadhaar,
      boolean pan,
      boolean licence,
      boolean registration,
      boolean insurance,
      int photos,
      String kind,
      String holder,
      String number,
      String ifsc,
      String upi,
      boolean accepted) {
    return new State(
        status,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        false,
        kind,
        holder,
        number,
        ifsc,
        upi,
        accepted,
        aadhaar,
        pan,
        licence,
        registration,
        insurance,
        photos);
  }

  private static Input complete() {
    Map<String, String> text = new LinkedHashMap<>();
    text.put("partnerType", "delivery_partner");
    text.put("name", " Asha Rao ");
    text.put("whatsappNumber", "9876543210");
    text.put("email", "asha@example.com");
    text.put("aadhaarNumber", "1234 1234 1234");
    text.put("panNumber", "abcde1234f");
    text.put("drivingLicenceNumber", "DL-12345");
    text.put("registrationCertificateNumber", "RC/12345");
    text.put("dateOfBirth", "1990-01-01");
    text.put("emergencyPhone", "+919876543211");
    text.put("referralCode", " ");
    text.put("policeConsent", "true");
    text.put("payoutKind", "UPI");
    text.put("upiId", "asha@okaxis");
    text.put("payoutAccepted", "true");
    text.put("partnerType", "medmate_employee");
    text.put("partnerType", "DELIVERY_PARTNER");
    return new Input(
        text, papers(), List.of(named(jpeg(), "pic.jpg")), List.of("12.97"), List.of("77.59"));
  }

  private static Input bank() {
    return text(
        "name",
        "Asha Rao",
        "email",
        "asha@example.com",
        "aadhaarNumber",
        "123412341234",
        "panNumber",
        "ABCDE1234F",
        "dateOfBirth",
        "1990-01-01",
        "emergencyPhone",
        "9876543210",
        "policeConsent",
        "true",
        "payoutKind",
        "bank",
        "accountHolder",
        "Asha Rao",
        "accountNumber",
        "123456789012",
        "ifsc",
        "hdfc0001234",
        "payoutAccepted",
        "true");
  }

  private static Map<String, Named> papers() {
    Map<String, Named> files = new LinkedHashMap<>();
    files.put("aadhaar", named(pdf(), "a.pdf"));
    files.put("pan", named(png(), "p.png"));
    files.put("driving_licence", named(jpeg(), null));
    files.put("registration_certificate", named(jpeg(), "rc.jpg"));
    files.put("insurance", named(jpeg(), "in.jpg"));
    files.put("ignored", named(new byte[0], "x"));
    return files;
  }

  private static Input text(String... pairs) {
    Map<String, String> text = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      text.put(pairs[i], pairs[i + 1]);
    }
    return new Input(text, Map.of(), List.of(), List.of(), List.of());
  }

  private static Input doc(String slot, byte[] body) {
    return new Input(Map.of(), Map.of(slot, named(body)), List.of(), List.of(), List.of());
  }

  private static Input photo(byte[] body, String latitude, String longitude) {
    return new Input(
        Map.of(), Map.of(), List.of(named(body)), List.of(latitude), List.of(longitude));
  }

  private static Input photos(int count) {
    List<Named> files = new java.util.ArrayList<>();
    List<String> latitudes = new java.util.ArrayList<>();
    List<String> longitudes = new java.util.ArrayList<>();
    for (int i = 0; i < count; i++) {
      files.add(named(jpeg()));
      latitudes.add("0");
      longitudes.add("0");
    }
    return new Input(Map.of(), Map.of(), files, latitudes, longitudes);
  }

  private static Named named(byte[] body) {
    return named(body, "photo.jpg");
  }

  private static Named named(byte[] body, String name) {
    return new Named(name, body);
  }

  private static byte[] jpeg() {
    return new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0};
  }

  private static byte[] png() {
    return new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a};
  }

  private static byte[] pdf() {
    return new byte[] {'%', 'P', 'D', 'F'};
  }
}
