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
                        photos));
        assertThat(prepared.problem()).isNull();
        assertThat(prepared.conflict()).isNull();
        assertThat(prepared.complete()).isTrue();
        assertThat(prepared.values().aadhaarNumber()).isEqualTo("123456789012");
        assertThat(prepared.values().panNumber()).isEqualTo("ABCDE1234F");
        assertThat(prepared.documents()).hasSize(4);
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
        assertThat(tooFew.problem()).isEqualTo("Photos must be between 2 and 5");
        assertThat(RiderRules.presenceProblem(true, RiderVerificationStatus.PENDING))
                .isEqualTo("Rider is not approved");
        assertThat(RiderRules.presenceProblem(true, RiderVerificationStatus.APPROVED))
                .isNull();
        assertThat(RiderRules.presenceProblem(false, RiderVerificationStatus.INCOMPLETE))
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
                RiderVerificationStatus.PENDING,
                false);
    }

    private static Map<RiderDocumentSlot, RiderRules.Upload> requiredDocs() {
        Map<RiderDocumentSlot, RiderRules.Upload> docs = new EnumMap<>(RiderDocumentSlot.class);
        docs.put(RiderDocumentSlot.AADHAAR, upload("aadhaar.pdf", "application/pdf"));
        docs.put(RiderDocumentSlot.PAN, upload("pan.pdf", "application/pdf"));
        docs.put(RiderDocumentSlot.DRIVING_LICENCE, upload("dl.pdf", "application/pdf"));
        docs.put(RiderDocumentSlot.REGISTRATION_CERTIFICATE, upload("rc.pdf", "application/pdf"));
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
                photos);
    }
}
