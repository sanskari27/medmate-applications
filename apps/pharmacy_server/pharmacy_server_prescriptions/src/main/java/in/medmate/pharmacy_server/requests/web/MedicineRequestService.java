package in.medmate.pharmacy_server.requests.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.identity.access.Access;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.prescriptions.store.PrescriptionStore;
import in.medmate.pharmacy_server.requests.MedicineRequestRules;
import in.medmate.pharmacy_server.requests.store.MedicineRequestStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class MedicineRequestService {

    private final MedicineRequestStore requests;
    private final AddressStore addresses;
    private final PrescriptionStore prescriptions;
    private final Clock clock;

    public MedicineRequestService(
            MedicineRequestStore requests, AddressStore addresses, PrescriptionStore prescriptions, Clock clock) {
        this.requests = requests;
        this.addresses = addresses;
        this.prescriptions = prescriptions;
        this.clock = clock;
    }

    public MedicineRequestViews.Detail create(AccountPrincipal actor, JsonNode body) {
        requireCustomer(actor);
        MedicineRequestRules.Draft draft = MedicineRequestRules.draft(body, clock.instant());
        if (draft.problem() != null) {
            throw bad(draft.problem());
        }
        AddressStore.AddressRow address =
                addresses.find(actor.id(), draft.addressId()).orElseThrow(() -> bad("Choose a delivery address"));
        if (draft.prescriptionUploadId() != null) {
            PrescriptionStore.UploadRow upload = prescriptions
                    .find(draft.prescriptionUploadId())
                    .orElseThrow(() -> bad("Prescription was not found"));
            if (!actor.id().equals(upload.accountId())) {
                throw bad("Prescription was not found");
            }
        }
        UUID id = UUID.randomUUID();
        requests.insert(new MedicineRequestStore.RequestRow(
                id,
                actor.id(),
                null,
                draft.name(),
                draft.details(),
                draft.qty(),
                draft.prescription(),
                draft.prescriptionUploadId(),
                draft.timing(),
                draft.neededAt(),
                address.id(),
                addressLine(address),
                draft.phone(),
                draft.note(),
                "pending",
                null,
                null,
                clock.instant()));
        return detail(requests.find(id).orElseThrow(MedicineRequestService::missing));
    }

    public MedicineRequestViews.RequestList listMine(AccountPrincipal actor) {
        requireCustomer(actor);
        return new MedicineRequestViews.RequestList(summaries(requests.listForAccount(actor.id())));
    }

    public MedicineRequestViews.Detail readMine(AccountPrincipal actor, UUID id) {
        requireCustomer(actor);
        return detail(owned(actor, id));
    }

    @Transactional
    public MedicineRequestViews.Detail cancel(AccountPrincipal actor, UUID id) {
        requireCustomer(actor);
        MedicineRequestStore.RequestRow row = requests.lock(id).orElseThrow(MedicineRequestService::missing);
        if (!actor.id().equals(row.accountId())) {
            throw missing();
        }
        if (!"pending".equals(row.status())) {
            throw bad("This request is already closed");
        }
        if (requests.cancel(id) != 1) {
            throw conflict("This request is already closed");
        }
        return detail(requests.find(id).orElseThrow(MedicineRequestService::missing));
    }

    public MedicineRequestViews.RequestList list(AccountPrincipal actor, String status) {
        requirePharmacist(actor);
        String filter = MedicineRequestRules.statusFilter(status);
        if ("".equals(filter)) {
            throw bad("Status is not recognised");
        }
        return new MedicineRequestViews.RequestList(summaries(requests.list(filter)));
    }

    public MedicineRequestViews.Detail read(AccountPrincipal actor, UUID id) {
        requirePharmacist(actor);
        return detail(requests.find(id).orElseThrow(MedicineRequestService::missing));
    }

    @Transactional
    public MedicineRequestViews.Detail decide(AccountPrincipal actor, UUID id, JsonNode body) {
        requirePharmacist(actor);
        MedicineRequestRules.Decision decision = MedicineRequestRules.decision(body);
        if (decision.problem() != null) {
            throw bad(decision.problem());
        }
        MedicineRequestStore.RequestRow row = requests.lock(id).orElseThrow(MedicineRequestService::missing);
        if (!"pending".equals(row.status())) {
            throw bad("This request is already reviewed");
        }
        int updated = "complete".equals(decision.kind())
                ? requests.complete(id, actor.id(), clock.instant())
                : requests.reject(id, actor.id(), decision.reason(), clock.instant());
        if (updated != 1) {
            throw conflict("This request is already reviewed");
        }
        return detail(requests.find(id).orElseThrow(MedicineRequestService::missing));
    }

    private MedicineRequestStore.RequestRow owned(AccountPrincipal actor, UUID id) {
        MedicineRequestStore.RequestRow row = requests.find(id).orElseThrow(MedicineRequestService::missing);
        if (!actor.id().equals(row.accountId())) {
            throw missing();
        }
        return row;
    }

    private List<MedicineRequestViews.Summary> summaries(List<MedicineRequestStore.RequestRow> rows) {
        List<MedicineRequestViews.Summary> summaries = new ArrayList<>();
        for (MedicineRequestStore.RequestRow row : rows) {
            summaries.add(new MedicineRequestViews.Summary(
                    row.id(),
                    row.customerPhone(),
                    row.name(),
                    row.qty(),
                    row.prescription(),
                    row.timing(),
                    row.neededAt(),
                    row.status(),
                    row.createdAt(),
                    row.reviewedAt()));
        }
        return summaries;
    }

    private static MedicineRequestViews.Detail detail(MedicineRequestStore.RequestRow row) {
        return new MedicineRequestViews.Detail(
                row.id(),
                row.accountId(),
                row.customerPhone(),
                row.name(),
                row.details(),
                row.qty(),
                row.prescription(),
                row.prescriptionUploadId(),
                row.timing(),
                row.neededAt(),
                row.addressId(),
                row.addressLine(),
                row.phone(),
                row.note(),
                row.status(),
                row.rejectionReason(),
                row.createdAt(),
                row.reviewedAt());
    }

    private static String addressLine(AddressStore.AddressRow address) {
        String label =
                switch (address.label()) {
                    case "home" -> "Home";
                    case "work" -> "Work";
                    default -> "Other";
                };
        StringBuilder line = new StringBuilder(label).append(" · ").append(address.line1());
        if (address.line2() != null && !address.line2().isBlank()) {
            line.append(", ").append(address.line2());
        }
        line.append(", ").append(address.city());
        if (line.length() > 240) {
            return line.substring(0, 240);
        }
        return line.toString();
    }

    private static void requireCustomer(AccountPrincipal actor) {
        if (!CustomerAccess.allowed(actor)) {
            throw forbidden();
        }
    }

    private static void requirePharmacist(AccountPrincipal actor) {
        if (actor == null || !Access.platform(actor.accountType(), actor.disabled(), actor.subtypes(), "pharmacist")) {
            throw forbidden();
        }
    }

    private static ApiProblem missing() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Request was not found");
    }

    private static ApiProblem forbidden() {
        return new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", "This action is not allowed.");
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }
}
