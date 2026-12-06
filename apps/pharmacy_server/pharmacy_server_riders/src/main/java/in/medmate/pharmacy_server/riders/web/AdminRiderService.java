package in.medmate.pharmacy_server.riders.web;

import in.medmate.pharmacy_server.identity.access.Access;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.access.Verification;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.riders.RiderDocumentSlot;
import in.medmate.pharmacy_server.riders.RiderRules;
import in.medmate.pharmacy_server.riders.RiderVerificationStatus;
import in.medmate.pharmacy_server.riders.store.RiderStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.push.PushCopy;
import in.medmate.pharmacy_server.shared.web.PageQuery;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
public class AdminRiderService {

    private final RiderStore riders;
    private final DocumentStore documents;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public AdminRiderService(
            RiderStore riders, DocumentStore documents, Clock clock, ApplicationEventPublisher events) {
        this.riders = riders;
        this.documents = documents;
        this.clock = clock;
        this.events = events;
    }

    public RiderViews.RiderList list(AccountPrincipal actor, String rawStatus, PageQuery page) {
        requireCompliance(actor);
        List<String> statuses = statuses(rawStatus);
        return new RiderViews.RiderList(
                riders.list(statuses, page.size(), page.offset()).stream()
                        .map(AdminRiderService::summary)
                        .toList(),
                page.page(),
                page.size(),
                riders.count(statuses));
    }

    public RiderViews.RiderDetail detail(AccountPrincipal actor, UUID accountId) {
        requireCompliance(actor);
        RiderStore.ProfileRow row = riders.find(accountId)
                .or(() -> riders.findRiderAccount(accountId))
                .orElseThrow(AdminRiderService::missing);
        Map<String, String> docs = new LinkedHashMap<>();
        for (RiderStore.DocumentRow document : riders.documents(accountId)) {
            docs.put(
                    document.slot().wire(),
                    "/api/v1/admin/riders/" + accountId + "/documents/"
                            + document.slot().wire());
        }
        List<RiderViews.PhotoView> photos = new ArrayList<>();
        for (RiderStore.PhotoRow photo : riders.photos(accountId)) {
            photos.add(new RiderViews.PhotoView(
                    photo.id().toString(),
                    photo.latitude(),
                    photo.longitude(),
                    "/api/v1/admin/riders/" + accountId + "/photos/" + photo.id()));
        }
        return new RiderViews.RiderDetail(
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
                docs,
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

    private static String text(java.time.LocalDate value) {
        return value == null ? null : value.toString();
    }

    @Transactional
    public RiderViews.ReviewResponse review(
            AccountPrincipal actor, UUID accountId, String rawDecision, String comment) {
        requireCompliance(actor);
        RiderStore.ProfileRow row = riders.find(accountId).orElseThrow(AdminRiderService::missing);
        if (row.status() != RiderVerificationStatus.PENDING && row.status() != RiderVerificationStatus.REJECTED) {
            throw new ApiProblem(HttpStatus.CONFLICT, "Conflict", "The rider is not waiting for this decision");
        }
        Verification.Decision decision = Verification.Decision.parse(rawDecision);
        if (decision == null) {
            throw bad("Decision is required");
        }
        String problem = RiderRules.reviewCommentProblem(decision == Verification.Decision.REJECT, comment);
        if (problem != null) {
            throw bad(problem);
        }
        String storedComment = comment == null || comment.isBlank() ? null : comment.trim();
        RiderVerificationStatus status = decision == Verification.Decision.APPROVE
                ? RiderVerificationStatus.APPROVED
                : RiderVerificationStatus.REJECTED;
        riders.review(accountId, status, storedComment, actor.id(), clock.instant());
        if (status == RiderVerificationStatus.APPROVED) {
            events.publishEvent(PushCopy.riderApproved(accountId));
        } else {
            events.publishEvent(PushCopy.riderRejected(accountId, storedComment));
        }
        RiderStore.ProfileRow updated = riders.find(accountId).orElseThrow(AdminRiderService::missing);
        return new RiderViews.ReviewResponse(
                updated.accountId().toString(), updated.status().wire(), updated.reviewComment(), updated.online());
    }

    public RiderViews.StoredFile openDocument(AccountPrincipal actor, UUID accountId, String rawSlot) {
        requireCompliance(actor);
        RiderDocumentSlot slot = RiderDocumentSlot.parse(rawSlot);
        if (slot == null) {
            throw bad("Document slot is not valid");
        }
        riders.find(accountId).orElseThrow(AdminRiderService::missing);
        RiderStore.DocumentRow row =
                riders.document(accountId, slot).orElseThrow(() -> missing("Document was not found"));
        return open(row.objectKey());
    }

    public RiderViews.StoredFile openPhoto(AccountPrincipal actor, UUID accountId, UUID photoId) {
        requireCompliance(actor);
        riders.find(accountId).orElseThrow(AdminRiderService::missing);
        RiderStore.PhotoRow row = riders.photo(accountId, photoId).orElseThrow(() -> missing("Photo was not found"));
        return open(row.objectKey());
    }

    private RiderViews.StoredFile open(String objectKey) {
        DocumentStore.Stored stored = documents.get(objectKey).orElseThrow(() -> missing("Document was not found"));
        return new RiderViews.StoredFile(stored.contentType(), stored.body());
    }

    private static List<String> statuses(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank() || "all".equalsIgnoreCase(rawStatus.trim())) {
            return Arrays.stream(RiderVerificationStatus.values())
                    .map(RiderVerificationStatus::wire)
                    .toList();
        }
        RiderVerificationStatus status = RiderVerificationStatus.parse(rawStatus);
        if (status == null) {
            throw bad("Status is not valid");
        }
        return List.of(status.wire());
    }

    private static RiderViews.RiderSummary summary(RiderStore.ListedRider listed) {
        RiderStore.ProfileRow row = listed.profile();
        return new RiderViews.RiderSummary(
                row.accountId().toString(),
                row.phone(),
                row.name(),
                row.partnerType() == null ? null : row.partnerType().wire(),
                row.status().wire(),
                text(row.submittedAt()),
                listed.completedOrders());
    }

    private static void requireCompliance(AccountPrincipal actor) {
        if (!Access.platform(actor.accountType(), actor.disabled(), actor.subtypes(), "compliance")) {
            throw new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "Compliance review is not allowed");
        }
    }

    private static String text(java.time.Instant value) {
        return value == null ? null : value.toString();
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem missing() {
        return missing("Rider was not found");
    }

    private static ApiProblem missing(String detail) {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", detail);
    }
}
