package in.medmate.pharmacy_server.riders;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RiderRulesTest {

    @Test
    void partialEditableFieldsAreAccepted() {
        RiderRules.Prepared prepared = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        "DELIVERY_PARTNER",
                        true,
                        "Ravi Kumar",
                        true,
                        "9845012345",
                        true,
                        "ravi@example.com",
                        true,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of()));
        assertThat(prepared.problem()).isNull();
        assertThat(prepared.conflict()).isNull();
        assertThat(prepared.complete()).isFalse();
        assertThat(prepared.values().partnerType()).isEqualTo(RiderPartnerType.DELIVERY_PARTNER);
        assertThat(prepared.values().whatsappNumber()).isEqualTo("+919845012345");
    }

    @Test
    void completeProfileBecomesReadyForPending() {
        Map<RiderDocumentSlot, RiderRules.Upload> docs = requiredDocs();
        List<RiderRules.PhotoUpload> photos = List.of(photo(), photo());
        RiderRules.Prepared prepared = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        "MEDMATE_EMPLOYEE",
                        true,
                        "Ravi Kumar",
                        true,
                        "9845012345",
                        true,
                        "ravi@example.com",
                        true,
                        "123456789012",
                        true,
                        "ABCDE1234F",
                        true,
                        "KA01-2020-1234567",
                        true,
                        "KA01AB1234",
                        true,
                        docs,
                        photos,
                        onboarding()));
        assertThat(prepared.problem()).isNull();
        assertThat(prepared.conflict()).isNull();
        assertThat(prepared.complete()).isTrue();
        assertThat(prepared.values().onboarding().referralCode()).isEqualTo("MMIP421");
        assertThat(prepared.values().onboarding().payoutKind()).isEqualTo("bank");
        assertThat(prepared.values().aadhaarNumber()).isEqualTo("123456789012");
        assertThat(prepared.values().panNumber()).isEqualTo("ABCDE1234F");
        assertThat(prepared.documents()).hasSize(5);
        RiderRules.Prepared missingInsurance = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        "MEDMATE_EMPLOYEE",
                        true,
                        "Ravi Kumar",
                        true,
                        "9845012345",
                        true,
                        "ravi@example.com",
                        true,
                        "123456789012",
                        true,
                        "ABCDE1234F",
                        true,
                        "KA01-2020-1234567",
                        true,
                        "KA01AB1234",
                        true,
                        docsWithout(RiderDocumentSlot.INSURANCE),
                        photos,
                        onboarding()));
        assertThat(missingInsurance.problem()).isNull();
        assertThat(missingInsurance.complete()).isFalse();
        assertThat(prepared.photos()).hasSize(2);
    }

    @Test
    void filledDocumentSlotsAreLocked() {
        RiderRules.Current current = filled();
        RiderRules.Prepared rewriteNumber = RiderRules.prepare(
                current,
                patch(
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        "999999999999",
                        true,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of()));
        assertThat(rewriteNumber.conflict()).isEqualTo("Aadhaar number cannot be changed");

        Map<RiderDocumentSlot, RiderRules.Upload> docs = new EnumMap<>(RiderDocumentSlot.class);
        docs.put(RiderDocumentSlot.PAN, upload("pan.pdf", "application/pdf"));
        RiderRules.Prepared rewriteDoc = RiderRules.prepare(
                current,
                patch(
                        null, false, null, false, null, false, null, false, null, false, null, false, null, false, null,
                        false, docs, List.of()));
        assertThat(rewriteDoc.conflict()).isEqualTo("Document cannot be changed");

        RiderRules.Prepared rewritePhotos = RiderRules.prepare(
                current,
                patch(
                        null,
                        false,
                        "New Name",
                        true,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of(photo(), photo())));
        assertThat(rewritePhotos.conflict()).isEqualTo("Photos cannot be changed");
    }

    @Test
    void incompleteProfileDetailsCanBeChanged() {
        Map<RiderDocumentSlot, RiderRules.Upload> docs = new EnumMap<>(RiderDocumentSlot.class);
        docs.put(RiderDocumentSlot.AADHAAR, upload("aadhaar-new.pdf", "application/pdf"));
        docs.put(RiderDocumentSlot.PAN, upload("pan-new.pdf", "application/pdf"));
        RiderRules.Prepared prepared = RiderRules.prepare(
                profile(RiderVerificationStatus.INCOMPLETE),
                patch(
                        "MEDMATE_EMPLOYEE",
                        true,
                        "New Name",
                        true,
                        "9845099999",
                        true,
                        "new@example.com",
                        true,
                        "9999 9999 9999",
                        true,
                        "QWERT1234Y",
                        true,
                        "KA02-2021-7654321",
                        true,
                        "KA02CD5678",
                        true,
                        docs,
                        List.of(photo(), photo()),
                        onboarding()));
        assertThat(prepared.conflict()).isNull();
        assertThat(prepared.problem()).isNull();
        assertThat(prepared.values().name()).isEqualTo("New Name");
        assertThat(prepared.values().aadhaarNumber()).isEqualTo("999999999999");
        assertThat(prepared.values().panNumber()).isEqualTo("QWERT1234Y");
        assertThat(prepared.values().drivingLicenceNumber()).isEqualTo("KA02-2021-7654321");
        assertThat(prepared.values().registrationCertificateNumber()).isEqualTo("KA02CD5678");
        assertThat(prepared.values().onboarding().emergencyPhone()).isEqualTo("+919845012345");
        assertThat(prepared.documents()).containsKeys(RiderDocumentSlot.AADHAAR, RiderDocumentSlot.PAN);
        assertThat(prepared.photos()).hasSize(2);
    }

    @Test
    void photoBoundsAndPresenceAreChecked() {
        RiderRules.Prepared tooFew = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of(photo())));
        assertThat(tooFew.problem()).isNull();
        List<RiderRules.PhotoUpload> tooManyPhotos = List.of(photo(), photo(), photo(), photo(), photo(), photo());
        RiderRules.Prepared tooMany = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        tooManyPhotos));
        assertThat(tooMany.problem()).isEqualTo("Photos must be between 1 and 5");
        assertThat(RiderRules.presenceProblem(true, RiderVerificationStatus.PENDING))
                .isEqualTo("Rider is not approved");
        assertThat(RiderRules.presenceProblem(true, RiderVerificationStatus.APPROVED))
                .isNull();
        assertThat(RiderRules.presenceProblem(false, RiderVerificationStatus.INCOMPLETE))
                .isNull();
        assertThat(RiderRules.presenceProblem(false, RiderVerificationStatus.APPROVED, true))
                .isEqualTo("Your ride is in progress");
        assertThat(RiderRules.presenceProblem(false, RiderVerificationStatus.APPROVED, false))
                .isNull();
        assertThat(RiderRules.presenceProblem(true, RiderVerificationStatus.APPROVED, true))
                .isNull();
        assertThat(RiderRules.reviewCommentProblem(true, " ")).isEqualTo("A comment is required");
        assertThat(RiderRules.reviewCommentProblem(false, null)).isNull();
    }

    @Test
    void mismatchedPhotoCoordinatesAreDetected() {
        assertThat(RiderRules.photos(List.of(upload("a.jpg", "image/jpeg")), List.of(12.0), List.of()))
                .isNull();
        assertThat(RiderRules.photos(
                        List.of(upload("a.jpg", "image/jpeg"), upload("b.jpg", "image/jpeg")),
                        List.of(12.0, 13.0),
                        List.of(77.0, 78.0)))
                .hasSize(2);
    }

    private static RiderRules.Current filled() {
        return profile(RiderVerificationStatus.PENDING);
    }

    private static RiderRules.Current profile(RiderVerificationStatus status) {
        Map<RiderDocumentSlot, Boolean> documents = new EnumMap<>(RiderDocumentSlot.class);
        for (RiderDocumentSlot slot : RiderDocumentSlot.values()) {
            documents.put(slot, slot != RiderDocumentSlot.INSURANCE);
        }
        return new RiderRules.Current(
                RiderPartnerType.DELIVERY_PARTNER,
                "Ravi",
                "+919845012345",
                "ravi@example.com",
                "123456789012",
                "ABCDE1234F",
                "KA01-2020-1234567",
                "KA01AB1234",
                documents,
                2,
                status,
                false,
                RiderRules.Onboarding.empty());
    }

    @Test
    void onboardingFieldsAreCheckedBeforeAProfileCanBeSubmitted() {
        RiderRules.Prepared underAge = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        null,
                        false,
                        "Ravi Kumar",
                        true,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of(),
                        input("2010-01-01", "9845012345", "", "true", "upi", null, null, null, "ravi@okhdfc", "true")));
        assertThat(underAge.problem()).isEqualTo("You must be 18 or older");

        RiderRules.Prepared upi = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        null,
                        false,
                        "Ravi Kumar",
                        true,
                        null,
                        false,
                        null,
                        false,
                        "123456789012",
                        true,
                        "ABCDE1234F",
                        true,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of(photo()),
                        input(
                                "15/01/1990",
                                "9845012345",
                                "mmip421",
                                "true",
                                "upi",
                                null,
                                null,
                                null,
                                "ravi@okhdfc",
                                "true")));
        assertThat(upi.problem()).isNull();
        assertThat(upi.complete()).isFalse();
        assertThat(upi.values().onboarding().dateOfBirth()).isEqualTo(java.time.LocalDate.of(1990, 1, 15));
        assertThat(upi.values().onboarding().upiId()).isEqualTo("ravi@okhdfc");
        assertThat(upi.values().onboarding().accountNumber()).isNull();

        RiderRules.Prepared badIfsc = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of(),
                        input(null, null, null, null, "bank", "Ravi Kumar", "123456789", "BAD", null, "true")));
        assertThat(badIfsc.problem()).isEqualTo("IFSC is not valid");

        RiderRules.Prepared badDate = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of(),
                        input("1990-13-40", null, null, null, null, null, null, null, null, null)));
        assertThat(badDate.problem()).isEqualTo("Date of birth is not valid");

        RiderRules.Prepared badPhone = RiderRules.prepare(
                RiderRules.empty(),
                patch(
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        null,
                        false,
                        Map.of(),
                        List.of(),
                        input("1990-01-15", "123", " ", "maybe", "cash", "1", "12", null, "not-upi", "yes")));
        assertThat(badPhone.problem()).isEqualTo("Emergency contact is not valid");
    }

    private static RiderRules.OnboardingInput input(
            String dob,
            String emergency,
            String referral,
            String consent,
            String kind,
            String holder,
            String account,
            String ifsc,
            String upi,
            String accepted) {
        return new RiderRules.OnboardingInput(
                dob,
                dob != null,
                emergency,
                emergency != null,
                referral,
                referral != null,
                consent,
                consent != null,
                kind,
                kind != null,
                holder,
                holder != null,
                account,
                account != null,
                ifsc,
                ifsc != null,
                upi,
                upi != null,
                accepted,
                accepted != null);
    }

    private static RiderRules.OnboardingInput onboarding() {
        return input(
                "1990-01-15",
                "9845012345",
                "MMIP421",
                "true",
                "bank",
                "Ravi Kumar",
                "123456789012",
                "HDFC0001234",
                null,
                "true");
    }

    private static Map<RiderDocumentSlot, RiderRules.Upload> docsWithout(RiderDocumentSlot slot) {
        Map<RiderDocumentSlot, RiderRules.Upload> docs = requiredDocs();
        docs.remove(slot);
        return docs;
    }

    private static Map<RiderDocumentSlot, RiderRules.Upload> requiredDocs() {
        Map<RiderDocumentSlot, RiderRules.Upload> docs = new EnumMap<>(RiderDocumentSlot.class);
        docs.put(RiderDocumentSlot.AADHAAR, upload("aadhaar.pdf", "application/pdf"));
        docs.put(RiderDocumentSlot.PAN, upload("pan.pdf", "application/pdf"));
        docs.put(RiderDocumentSlot.DRIVING_LICENCE, upload("dl.pdf", "application/pdf"));
        docs.put(RiderDocumentSlot.REGISTRATION_CERTIFICATE, upload("rc.pdf", "application/pdf"));
        docs.put(RiderDocumentSlot.INSURANCE, upload("insurance.pdf", "application/pdf"));
        return docs;
    }

    private static RiderRules.PhotoUpload photo() {
        return new RiderRules.PhotoUpload(upload("selfie.jpg", "image/jpeg"), 12.9716, 77.5946);
    }

    private static RiderRules.Upload upload(String name, String type) {
        return new RiderRules.Upload(name, type, new byte[] {1, 2, 3});
    }

    private static RiderRules.Patch patch(
            String partnerType,
            boolean partnerTypePresent,
            String name,
            boolean namePresent,
            String whatsappNumber,
            boolean whatsappPresent,
            String email,
            boolean emailPresent,
            String aadhaarNumber,
            boolean aadhaarPresent,
            String panNumber,
            boolean panPresent,
            String drivingLicenceNumber,
            boolean drivingLicencePresent,
            String registrationCertificateNumber,
            boolean registrationPresent,
            Map<RiderDocumentSlot, RiderRules.Upload> documents,
            List<RiderRules.PhotoUpload> photos) {
        return patch(
                partnerType,
                partnerTypePresent,
                name,
                namePresent,
                whatsappNumber,
                whatsappPresent,
                email,
                emailPresent,
                aadhaarNumber,
                aadhaarPresent,
                panNumber,
                panPresent,
                drivingLicenceNumber,
                drivingLicencePresent,
                registrationCertificateNumber,
                registrationPresent,
                documents,
                photos,
                RiderRules.OnboardingInput.none());
    }

    private static RiderRules.Patch patch(
            String partnerType,
            boolean partnerTypePresent,
            String name,
            boolean namePresent,
            String whatsappNumber,
            boolean whatsappPresent,
            String email,
            boolean emailPresent,
            String aadhaarNumber,
            boolean aadhaarPresent,
            String panNumber,
            boolean panPresent,
            String drivingLicenceNumber,
            boolean drivingLicencePresent,
            String registrationCertificateNumber,
            boolean registrationPresent,
            Map<RiderDocumentSlot, RiderRules.Upload> documents,
            List<RiderRules.PhotoUpload> photos,
            RiderRules.OnboardingInput onboarding) {
        return new RiderRules.Patch(
                RiderPartnerType.parse(partnerType),
                partnerTypePresent,
                name,
                namePresent,
                whatsappNumber,
                whatsappPresent,
                email,
                emailPresent,
                aadhaarNumber,
                aadhaarPresent,
                panNumber,
                panPresent,
                drivingLicenceNumber,
                drivingLicencePresent,
                registrationCertificateNumber,
                registrationPresent,
                documents,
                photos,
                onboarding);
    }
}
