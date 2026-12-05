package in.medmate.pharmacy_server.requests.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.cart.CartRules;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.cart.web.CartService;
import in.medmate.pharmacy_server.cart.web.CartViews;
import in.medmate.pharmacy_server.catalog.CatalogDocuments;
import in.medmate.pharmacy_server.catalog.CatalogRules;
import in.medmate.pharmacy_server.catalog.CatalogStore;
import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.customer.store.AddressStore;
import in.medmate.pharmacy_server.identity.access.Access;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.prescriptions.store.PrescriptionStore;
import in.medmate.pharmacy_server.requests.MedicineRequestRules;
import in.medmate.pharmacy_server.requests.store.MedicineRequestStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.push.PushCopy;
import in.medmate.pharmacy_server.stock.store.StockStore;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class MedicineRequestService {

    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private final MedicineRequestStore requests;
    private final AddressStore addresses;
    private final PrescriptionStore prescriptions;
    private final CatalogStore catalog;
    private final StockStore stock;
    private final CartStore carts;
    private final CartService cart;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public MedicineRequestService(
            MedicineRequestStore requests,
            AddressStore addresses,
            PrescriptionStore prescriptions,
            CatalogStore catalog,
            StockStore stock,
            CartStore carts,
            CartService cart,
            Clock clock,
            ApplicationEventPublisher events) {
        this.requests = requests;
        this.addresses = addresses;
        this.prescriptions = prescriptions;
        this.catalog = catalog;
        this.stock = stock;
        this.carts = carts;
        this.cart = cart;
        this.clock = clock;
        this.events = events;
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

    @Transactional
    public CartViews.Cart addToCart(AccountPrincipal actor, UUID id) {
        requireCustomer(actor);
        MedicineRequestStore.RequestRow row = owned(actor, id);
        if (!"completed".equals(row.status()) || row.productId() == null) {
            throw bad("This request is not completed");
        }
        Instant now = clock.instant();
        carts.ensure(actor.id(), now);
        Map<String, Integer> current = new HashMap<>();
        for (CartStore.LineRow line : carts.lines(actor.id())) {
            current.put(line.productId(), line.qty());
        }
        if (!current.containsKey(row.productId()) && current.size() >= CartRules.MAX_LINES) {
            throw bad("Cart is full");
        }
        carts.saveLine(
                actor.id(),
                row.productId(),
                MedicineRequestRules.mergedQty(current.getOrDefault(row.productId(), 0), row.qty()),
                now);
        return cart.get(actor);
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

    public MedicineRequestViews.MedicineList medicines(AccountPrincipal actor, String query) {
        requirePharmacist(actor);
        CatalogRules.Query parsed = CatalogRules.search(query, "50");
        if (parsed.problem() != null) {
            throw bad(parsed.problem());
        }
        Set<String> available = new HashSet<>(
                stock.availableProductIds(YearMonth.now(clock.withZone(ZONE)).toString()));
        CatalogDocuments.SearchResponse found = catalog.search(parsed.text(), parsed.limit());
        List<MedicineRequestViews.Medicine> medicines = new ArrayList<>();
        for (CatalogDocuments.DrugSummary drug : found.drug()) {
            addMedicine(medicines, available, drug.productId(), drug.displayName(), drug.productName());
        }
        for (CatalogDocuments.FmcgSummary fmcg : found.fmcg()) {
            addMedicine(medicines, available, fmcg.productId(), fmcg.displayName(), fmcg.productName());
        }
        return new MedicineRequestViews.MedicineList(medicines);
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
        int updated;
        if ("complete".equals(decision.kind())) {
            CatalogStore.Found found = catalog.findMany(List.of(decision.productId()));
            if (!found.missing().isEmpty()) {
                throw bad("Medicine was not found in the catalogue");
            }
            Set<String> available = new HashSet<>(stock.availableProductIds(
                    YearMonth.now(clock.withZone(ZONE)).toString()));
            if (!available.contains(decision.productId())) {
                throw bad("Medicine is not stocked at a pharmacy");
            }
            updated = requests.complete(id, actor.id(), decision.productId(), label(found), clock.instant());
            if (updated == 1) {
                events.publishEvent(PushCopy.medicineAvailable(row.accountId(), id, label(found)));
            }
        } else {
            updated = requests.reject(id, actor.id(), decision.reason(), clock.instant());
            if (updated == 1) {
                events.publishEvent(PushCopy.medicineRejected(row.accountId(), id, decision.reason()));
            }
        }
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
                row.productId(),
                row.productName(),
                row.createdAt(),
                row.reviewedAt());
    }

    private static void addMedicine(
            List<MedicineRequestViews.Medicine> medicines,
            Set<String> available,
            String productId,
            String displayName,
            String productName) {
        if (productId == null || !available.contains(productId) || medicines.size() >= 20) {
            return;
        }
        medicines.add(new MedicineRequestViews.Medicine(productId, label(displayName, productName, productId)));
    }

    private static String label(CatalogStore.Found found) {
        if (!found.drug().isEmpty()) {
            CatalogDocuments.DrugDetail drug = found.drug().get(0);
            return label(drug.displayName(), drug.productName(), drug.productId());
        }
        if (!found.fmcg().isEmpty()) {
            CatalogDocuments.FmcgDetail fmcg = found.fmcg().get(0);
            return label(fmcg.displayName(), fmcg.productName(), fmcg.productId());
        }
        return "Medicine";
    }

    private static String label(String displayName, String productName, String productId) {
        String name = displayName != null && !displayName.isBlank() ? displayName : productName;
        if (name == null || name.isBlank()) {
            name = productId;
        }
        name = name.trim();
        if (name.length() > 120) {
            return name.substring(0, 120);
        }
        return name;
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
