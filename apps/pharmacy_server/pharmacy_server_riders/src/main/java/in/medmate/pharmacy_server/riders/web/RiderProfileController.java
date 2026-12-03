package in.medmate.pharmacy_server.riders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.web.Current;
import in.medmate.pharmacy_server.riders.RiderDocumentSlot;
import in.medmate.pharmacy_server.riders.RiderRules;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile({"local", "prod", "identity-it"})
public class RiderProfileController {

    private final RiderProfileService riders;

    public RiderProfileController(RiderProfileService riders) {
        this.riders = riders;
    }

    @GetMapping("/api/v1/rider/profile")
    public RiderViews.ProfileResponse read(Authentication authentication) {
        return riders.read(Current.require(authentication));
    }

    @PutMapping(path = "/api/v1/rider/profile", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RiderViews.ProfileResponse save(
            Authentication authentication,
            @RequestParam(required = false) String partnerType,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String whatsappNumber,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String aadhaarNumber,
            @RequestParam(required = false) String panNumber,
            @RequestParam(required = false) String drivingLicenceNumber,
            @RequestParam(required = false) String registrationCertificateNumber,
            @RequestParam(required = false) String dateOfBirth,
            @RequestParam(required = false) String emergencyPhone,
            @RequestParam(required = false) String referralCode,
            @RequestParam(required = false) String policeConsent,
            @RequestParam(required = false) String payoutKind,
            @RequestParam(required = false) String accountHolder,
            @RequestParam(required = false) String accountNumber,
            @RequestParam(required = false) String ifsc,
            @RequestParam(required = false) String upiId,
            @RequestParam(required = false) String payoutAccepted,
            @RequestPart(required = false) MultipartFile aadhaarDocument,
            @RequestPart(required = false) MultipartFile panDocument,
            @RequestPart(required = false) MultipartFile drivingLicenceDocument,
            @RequestPart(required = false) MultipartFile registrationCertificateDocument,
            @RequestPart(required = false) MultipartFile insuranceDocument,
            @RequestPart(required = false) List<MultipartFile> photos,
            @RequestParam(required = false) List<String> photoLatitudes,
            @RequestParam(required = false) List<String> photoLongitudes)
            throws IOException {
        Map<RiderDocumentSlot, RiderRules.Upload> documents = new EnumMap<>(RiderDocumentSlot.class);
        put(documents, RiderDocumentSlot.AADHAAR, aadhaarDocument);
        put(documents, RiderDocumentSlot.PAN, panDocument);
        put(documents, RiderDocumentSlot.DRIVING_LICENCE, drivingLicenceDocument);
        put(documents, RiderDocumentSlot.REGISTRATION_CERTIFICATE, registrationCertificateDocument);
        put(documents, RiderDocumentSlot.INSURANCE, insuranceDocument);

        List<RiderRules.Upload> photoUploads = uploads(photos);
        List<Double> latitudes = RiderProfileService.numbers(photoLatitudes);
        List<Double> longitudes = RiderProfileService.numbers(photoLongitudes);
        List<RiderRules.PhotoUpload> photoBatch = RiderRules.photos(photoUploads, latitudes, longitudes);
        if (photoBatch == null) {
            throw new ApiProblem(
                    HttpStatus.BAD_REQUEST, "Bad request", "Photos must include matching latitudes and longitudes");
        }

        return riders.save(
                Current.require(authentication),
                RiderProfileService.patch(
                        partnerType,
                        partnerType != null,
                        name,
                        name != null,
                        whatsappNumber,
                        whatsappNumber != null,
                        email,
                        email != null,
                        aadhaarNumber,
                        aadhaarNumber != null,
                        panNumber,
                        panNumber != null,
                        drivingLicenceNumber,
                        drivingLicenceNumber != null,
                        registrationCertificateNumber,
                        registrationCertificateNumber != null,
                        documents,
                        photoBatch,
                        new RiderRules.OnboardingInput(
                                dateOfBirth,
                                dateOfBirth != null,
                                emergencyPhone,
                                emergencyPhone != null,
                                referralCode,
                                referralCode != null,
                                policeConsent,
                                policeConsent != null,
                                payoutKind,
                                payoutKind != null,
                                accountHolder,
                                accountHolder != null,
                                accountNumber,
                                accountNumber != null,
                                ifsc,
                                ifsc != null,
                                upiId,
                                upiId != null,
                                payoutAccepted,
                                payoutAccepted != null)));
    }

    @PostMapping("/api/v1/rider/presence")
    public RiderViews.PresenceResponse presence(Authentication authentication, @RequestBody JsonNode body) {
        return riders.presence(Current.require(authentication), body);
    }

    @GetMapping("/api/v1/rider/documents/{slot}")
    public ResponseEntity<byte[]> document(Authentication authentication, @PathVariable String slot) {
        RiderViews.StoredFile stored = riders.openDocument(Current.require(authentication), slot);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.contentType()))
                .cacheControl(CacheControl.noStore())
                .body(stored.body());
    }

    @GetMapping("/api/v1/rider/photos/{photoId}")
    public ResponseEntity<byte[]> photo(Authentication authentication, @PathVariable UUID photoId) {
        RiderViews.StoredFile stored = riders.openPhoto(Current.require(authentication), photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.contentType()))
                .cacheControl(CacheControl.noStore())
                .body(stored.body());
    }

    private static void put(
            Map<RiderDocumentSlot, RiderRules.Upload> documents, RiderDocumentSlot slot, MultipartFile file)
            throws IOException {
        RiderRules.Upload upload = read(file);
        if (upload != null) {
            documents.put(slot, upload);
        }
    }

    private static List<RiderRules.Upload> uploads(List<MultipartFile> files) throws IOException {
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        List<RiderRules.Upload> uploads = new ArrayList<>();
        for (MultipartFile file : files) {
            RiderRules.Upload upload = read(file);
            if (upload != null) {
                uploads.add(upload);
            }
        }
        return uploads;
    }

    private static RiderRules.Upload read(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        return RiderProfileService.upload(file.getOriginalFilename(), file.getContentType(), file.getBytes());
    }
}
