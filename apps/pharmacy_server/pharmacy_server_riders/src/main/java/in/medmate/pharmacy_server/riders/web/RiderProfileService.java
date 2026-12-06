package in.medmate.pharmacy_server.riders.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.riders.RiderAccess;
import in.medmate.pharmacy_server.riders.RiderDocumentSlot;
import in.medmate.pharmacy_server.riders.RiderRules;
import in.medmate.pharmacy_server.riders.RiderVerificationStatus;
import in.medmate.pharmacy_server.riders.live.RiderLive;
import in.medmate.pharmacy_server.riders.store.RiderStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
public class RiderProfileService {

    private final RiderStore riders;
    private final DocumentStore documents;
    private final RiderLive live;
    private final Clock clock;

    public RiderProfileService(RiderStore riders, DocumentStore documents, RiderLive live, Clock clock) {
        this.riders = riders;
        this.documents = documents;
        this.live = live;
        this.clock = clock;
    }

    public RiderViews.ProfileResponse read(AccountPrincipal actor) {
        requireRider(actor);
        ensure(actor.id());
        return view(actor.id());
    }

    @Transactional
    public RiderViews.ProfileResponse save(AccountPrincipal actor, RiderRules.Patch patch) {
        requireRider(actor);
        ensure(actor.id());
        RiderRules.Current current = current(actor.id());
        RiderRules.Prepared prepared = RiderRules.prepare(current, patch, LocalDate.now(clock));
        if (prepared.conflict() != null) {
            throw conflict(prepared.conflict());
        }
        if (prepared.problem() != null) {
            throw bad(prepared.problem());
        }
        Instant now = clock.instant();
        riders.saveProfile(actor.id(), prepared.values(), now);
        for (Map.Entry<RiderDocumentSlot, RiderRules.Upload> entry :
                prepared.documents().entrySet()) {
            writeDocument(actor.id(), entry.getKey(), entry.getValue(), now);
        }
        if (!prepared.photos().isEmpty()) {
            replacePhotos(actor.id(), prepared.photos(), now);
        }
        boolean resubmit = patch.onboarding() != null && patch.onboarding().acceptedPresent();
        if (prepared.complete()
                && (current.status() == RiderVerificationStatus.INCOMPLETE
                        || (current.status() == RiderVerificationStatus.REJECTED && resubmit))) {
            riders.markPending(actor.id(), now);
        }
        return view(actor.id());
    }

    @Transactional
    public RiderViews.PresenceResponse presence(AccountPrincipal actor, JsonNode body) {
        requireRider(actor);
        ensure(actor.id());
        if (body == null
                || !body.has("online")
                || body.get("online").isNull()
                || !body.get("online").isBoolean()) {
            throw bad("Online is required");
        }
        boolean online = body.get("online").asBoolean();
        RiderStore.ProfileRow row = riders.find(actor.id()).orElseThrow(RiderProfileService::missing);
        String problem = RiderRules.presenceProblem(online, row.status(), live.busy(actor.id()));
        if (problem != null) {
            throw conflict(problem);
        }
        riders.setOnline(actor.id(), online, clock.instant());
        if (online) {
            live.goOnline(actor.id());
        } else {
            live.goOffline(actor.id());
        }
        RiderStore.ProfileRow updated = riders.find(actor.id()).orElseThrow(RiderProfileService::missing);
        return new RiderViews.PresenceResponse(
                updated.online(), updated.status().wire());
    }

    public RiderViews.StoredFile openDocument(AccountPrincipal actor, String rawSlot) {
        requireRider(actor);
        RiderDocumentSlot slot = RiderDocumentSlot.parse(rawSlot);
        if (slot == null) {
            throw bad("Document slot is not valid");
        }
        RiderStore.DocumentRow row =
                riders.document(actor.id(), slot).orElseThrow(() -> missing("Document was not found"));
        return open(row.objectKey());
    }

    public RiderViews.StoredFile openPhoto(AccountPrincipal actor, UUID photoId) {
        requireRider(actor);
        RiderStore.PhotoRow row = riders.photo(actor.id(), photoId).orElseThrow(() -> missing("Photo was not found"));
        return open(row.objectKey());
    }

    private void writeDocument(UUID accountId, RiderDocumentSlot slot, RiderRules.Upload upload, Instant now) {
        String type = RiderRules.media(upload.contentType());
        String objectKey = "app-uploads/medmate-server/riders/" + accountId + "/documents/" + slot.wire();
        documents.put(objectKey, type, upload.body());
        riders.insertDocument(accountId, slot, fileName(upload.fileName(), slot.wire()), type, objectKey, now);
    }

    private void replacePhotos(UUID accountId, List<RiderRules.PhotoUpload> photos, Instant now) {
        for (RiderStore.PhotoRow existing : riders.photos(accountId)) {
            documents.delete(existing.objectKey());
        }
        riders.deletePhotos(accountId);
        writePhotos(accountId, photos, now);
    }

    private void writePhotos(UUID accountId, List<RiderRules.PhotoUpload> photos, Instant now) {
        int order = 0;
        for (RiderRules.PhotoUpload photo : photos) {
            UUID id = UUID.randomUUID();
            String type = RiderRules.media(photo.file().contentType());
            String objectKey = "app-uploads/medmate-server/riders/" + accountId + "/photos/" + id;
            documents.put(objectKey, type, photo.file().body());
            riders.insertPhoto(
                    id,
                    accountId,
                    order++,
                    fileName(photo.file().fileName(), "photo"),
                    type,
                    objectKey,
                    photo.latitude(),
                    photo.longitude(),
                    now);
        }
    }

    private RiderRules.Current current(UUID accountId) {
        RiderStore.ProfileRow row = riders.find(accountId).orElseThrow(RiderProfileService::missing);
        return new RiderRules.Current(
                row.partnerType(),
                row.name(),
                row.whatsappNumber(),
                row.email(),
                row.aadhaarNumber(),
                row.panNumber(),
                row.drivingLicenceNumber(),
                row.registrationCertificateNumber(),
                riders.documentFlags(accountId),
                riders.photos(accountId).size(),
                row.status(),
                row.online(),
                row.onboarding());
    }

    private RiderViews.ProfileResponse view(UUID accountId) {
        RiderStore.ProfileRow row = riders.find(accountId).orElseThrow(RiderProfileService::missing);
        Map<RiderDocumentSlot, Boolean> flags = riders.documentFlags(accountId);
        List<RiderViews.PhotoView> photos = new ArrayList<>();
        for (RiderStore.PhotoRow photo : riders.photos(accountId)) {
            photos.add(new RiderViews.PhotoView(
                    photo.id().toString(), photo.latitude(), photo.longitude(), "/api/v1/rider/photos/" + photo.id()));
        }
        return new RiderViews.ProfileResponse(
                row.accountId().toString(),
                row.phone(),
                row.partnerType() == null ? null : row.partnerType().wire(),
                row.name(),
                row.whatsappNumber(),
                row.email(),
                row.aadhaarNumber(),
                row.panNumber(),
                row.drivingLicenceNumber(),
                row.registrationCertificateNumber(),
                new RiderViews.DocumentFlag(
                        Boolean.TRUE.equals(flags.get(RiderDocumentSlot.AADHAAR)),
                        Boolean.TRUE.equals(flags.get(RiderDocumentSlot.PAN)),
                        Boolean.TRUE.equals(flags.get(RiderDocumentSlot.DRIVING_LICENCE)),
                        Boolean.TRUE.equals(flags.get(RiderDocumentSlot.REGISTRATION_CERTIFICATE)),
                        Boolean.TRUE.equals(flags.get(RiderDocumentSlot.INSURANCE))),
                photos,
                row.status().wire(),
                row.online(),
                text(row.submittedAt()),
                text(row.reviewedAt()),
                row.reviewComment(),
                text(row.onboarding().dateOfBirth()),
                row.onboarding().emergencyPhone(),
                row.onboarding().referralCode(),
                row.onboarding().policeConsent(),
                row.onboarding().payoutKind(),
                row.onboarding().accountHolder(),
                row.onboarding().accountNumber(),
                row.onboarding().ifsc(),
                row.onboarding().upiId(),
                row.onboarding().payoutAccepted());
    }

    private static String text(LocalDate value) {
        return value == null ? null : value.toString();
    }

    private void ensure(UUID accountId) {
        riders.ensure(accountId, clock.instant());
    }

    private RiderViews.StoredFile open(String objectKey) {
        DocumentStore.Stored stored = documents.get(objectKey).orElseThrow(() -> missing("Document was not found"));
        return new RiderViews.StoredFile(stored.contentType(), stored.body());
    }

    private static void requireRider(AccountPrincipal actor) {
        if (!RiderAccess.allowed(actor)) {
            throw forbidden();
        }
    }

    private static String fileName(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String name = raw.trim();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0 && slash + 1 < name.length()) {
            name = name.substring(slash + 1);
        }
        return name.isBlank() ? fallback : name;
    }

    private static String text(Instant value) {
        return value == null ? null : value.toString();
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }

    private static ApiProblem forbidden() {
        return new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "Rider access is required");
    }

    private static ApiProblem missing() {
        return missing("Rider was not found");
    }

    private static ApiProblem missing(String detail) {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", detail);
    }

    public static RiderRules.Patch patch(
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
        Map<RiderDocumentSlot, RiderRules.Upload> files =
                documents == null ? new EnumMap<>(RiderDocumentSlot.class) : documents;
        if (photos == null) {
            throw bad("Photos must include matching latitudes and longitudes");
        }
        return new RiderRules.Patch(
                in.medmate.pharmacy_server.riders.RiderPartnerType.parse(partnerType),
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
                files,
                photos,
                onboarding == null ? RiderRules.OnboardingInput.none() : onboarding);
    }

    public static RiderRules.Upload upload(String fileName, String contentType, byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        return new RiderRules.Upload(fileName, contentType == null ? "" : contentType, body);
    }

    public static Double number(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException exception) {
            return Double.NaN;
        }
    }

    public static List<Double> numbers(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        List<Double> values = new ArrayList<>();
        for (String item : raw) {
            Double value = number(item);
            values.add(value == null ? Double.NaN : value);
        }
        return values;
    }
}
