package in.medmate.pharmacy_server.prescriptions.web;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy_server.cart.CartRules;
import in.medmate.pharmacy_server.cart.store.CartStore;
import in.medmate.pharmacy_server.cart.web.CartService;
import in.medmate.pharmacy_server.cart.web.CartViews;
import in.medmate.pharmacy_server.catalog.CatalogDocuments;
import in.medmate.pharmacy_server.catalog.CatalogRules;
import in.medmate.pharmacy_server.catalog.CatalogStore;
import in.medmate.pharmacy_server.customer.CustomerAccess;
import in.medmate.pharmacy_server.identity.access.Access;
import in.medmate.pharmacy_server.identity.access.AccountPrincipal;
import in.medmate.pharmacy_server.identity.documents.DocumentStore;
import in.medmate.pharmacy_server.prescriptions.PrescriptionRules;
import in.medmate.pharmacy_server.prescriptions.store.PrescriptionStore;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.push.PushCopy;
import in.medmate.pharmacy_server.stock.store.StockStore;
import java.io.IOException;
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
import org.springframework.web.multipart.MultipartFile;

@Service
@Profile({"local", "prod", "identity-it"})
@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")
public class PrescriptionService {

    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private final PrescriptionStore uploads;
    private final DocumentStore documents;
    private final CatalogStore catalog;
    private final StockStore stock;
    private final CartStore carts;
    private final CartService cart;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public PrescriptionService(
            PrescriptionStore uploads,
            DocumentStore documents,
            CatalogStore catalog,
            StockStore stock,
            CartStore carts,
            CartService cart,
            Clock clock,
            ApplicationEventPublisher events) {
        this.uploads = uploads;
        this.documents = documents;
        this.catalog = catalog;
        this.stock = stock;
        this.carts = carts;
        this.cart = cart;
        this.clock = clock;
        this.events = events;
    }

    public PrescriptionViews.Detail upload(AccountPrincipal actor, MultipartFile file) {
        requireCustomer(actor);
        if (file == null || file.isEmpty()) {
            throw bad("Choose a prescription file");
        }
        String contentType = PrescriptionRules.contentType(file.getContentType());
        if (contentType == null) {
            throw bad("Prescription must be a PDF or image");
        }
        byte[] body = bytes(file);
        if (body.length > PrescriptionRules.MAX_BYTES) {
            throw bad("Prescription file is too large");
        }
        UUID id = UUID.randomUUID();
        String key = "prescriptions/" + actor.id() + "/" + id;
        documents.put(key, contentType, body);
        try {
            uploads.insert(
                    id,
                    actor.id(),
                    key,
                    contentType,
                    PrescriptionRules.fileName(file.getOriginalFilename()),
                    clock.instant());
        } catch (RuntimeException exception) {
            documents.delete(key);
            throw exception;
        }
        return detail(uploads.find(id).orElseThrow(PrescriptionService::missing));
    }

    public PrescriptionViews.UploadList listMine(AccountPrincipal actor) {
        requireCustomer(actor);
        return new PrescriptionViews.UploadList(summaries(uploads.listForAccount(actor.id())));
    }

    public PrescriptionViews.Detail readMine(AccountPrincipal actor, UUID id) {
        requireCustomer(actor);
        return detail(owned(actor, id));
    }

    public DocumentStore.Stored openMine(AccountPrincipal actor, UUID id) {
        requireCustomer(actor);
        return open(owned(actor, id));
    }

    @Transactional
    public CartViews.Cart addToCart(AccountPrincipal actor, UUID id) {
        requireCustomer(actor);
        PrescriptionStore.UploadRow upload = owned(actor, id);
        if (!"approved".equals(upload.status())) {
            throw bad("This prescription is not approved");
        }
        List<PrescriptionStore.LineRow> approved = uploads.lines(id);
        if (approved.isEmpty()) {
            throw bad("This prescription has no medicines");
        }
        Instant now = clock.instant();
        carts.ensure(actor.id(), now);
        Map<String, Integer> current = new HashMap<>();
        for (CartStore.LineRow line : carts.lines(actor.id())) {
            current.put(line.productId(), line.qty());
        }
        int count = current.size();
        for (PrescriptionStore.LineRow line : approved) {
            if (!current.containsKey(line.productId())) {
                count++;
            }
        }
        if (count > CartRules.MAX_LINES) {
            throw bad("Cart is full");
        }
        for (PrescriptionStore.LineRow line : approved) {
            carts.saveLine(
                    actor.id(),
                    line.productId(),
                    PrescriptionRules.mergedQty(current.getOrDefault(line.productId(), 0), line.qty()),
                    now);
        }
        carts.attachPrescription(actor.id(), id, now);
        return cart.get(actor);
    }

    public PrescriptionViews.UploadList list(AccountPrincipal actor, String status) {
        requireReviewer(actor);
        String filter = PrescriptionRules.statusFilter(status);
        if ("".equals(filter)) {
            throw bad("Status is not recognised");
        }
        return new PrescriptionViews.UploadList(summaries(uploads.list(filter)));
    }

    public PrescriptionViews.Detail read(AccountPrincipal actor, UUID id) {
        requireReviewer(actor);
        return detail(uploads.find(id).orElseThrow(PrescriptionService::missing));
    }

    public DocumentStore.Stored open(AccountPrincipal actor, UUID id) {
        requireReviewer(actor);
        return open(uploads.find(id).orElseThrow(PrescriptionService::missing));
    }

    public PrescriptionViews.MedicineList medicines(AccountPrincipal actor, String query) {
        requireReviewer(actor);
        CatalogRules.Query parsed = CatalogRules.search(query, "50");
        if (parsed.problem() != null) {
            throw bad(parsed.problem());
        }
        Set<String> available = new HashSet<>(
                stock.availableProductIds(YearMonth.now(clock.withZone(ZONE)).toString()));
        CatalogDocuments.SearchResponse found = catalog.search(parsed.text(), parsed.limit());
        List<PrescriptionViews.Medicine> medicines = new ArrayList<>();
        for (CatalogDocuments.DrugSummary drug : found.drug()) {
            addMedicine(medicines, available, drug.productId(), drug.displayName(), drug.productName());
        }
        for (CatalogDocuments.FmcgSummary fmcg : found.fmcg()) {
            addMedicine(medicines, available, fmcg.productId(), fmcg.displayName(), fmcg.productName());
        }
        return new PrescriptionViews.MedicineList(medicines);
    }

    @Transactional
    public PrescriptionViews.Detail decide(AccountPrincipal actor, UUID id, JsonNode body) {
        requireReviewer(actor);
        PrescriptionRules.Decision decision = PrescriptionRules.decision(body);
        if (decision.problem() != null) {
            throw bad(decision.problem());
        }
        PrescriptionStore.UploadRow upload = uploads.lock(id).orElseThrow(PrescriptionService::missing);
        String reviewProblem = PrescriptionRules.reviewProblem(upload.status());
        if (reviewProblem != null) {
            throw conflict(reviewProblem);
        }
        Instant now = clock.instant();
        if ("reject".equals(decision.kind())) {
            if (uploads.reject(id, actor.id(), decision.reason(), now) != 1) {
                throw conflict("This prescription is already reviewed");
            }
            events.publishEvent(PushCopy.prescriptionRejected(upload.accountId(), id, decision.reason()));
            return detail(uploads.find(id).orElseThrow(PrescriptionService::missing));
        }
        List<String> productIds = new ArrayList<>();
        for (PrescriptionRules.Line line : decision.lines()) {
            productIds.add(line.productId());
        }
        CatalogStore.Found found = catalog.findMany(productIds);
        if (!found.missing().isEmpty()) {
            throw bad("Medicine was not found in the catalogue");
        }
        Set<String> available = new HashSet<>(
                stock.availableProductIds(YearMonth.now(clock.withZone(ZONE)).toString()));
        if (!PrescriptionRules.unstocked(productIds, available).isEmpty()) {
            throw bad("Medicine is not stocked at a pharmacy");
        }
        Map<String, String> names = names(found);
        if (uploads.approve(id, actor.id(), now) != 1) {
            throw conflict("This prescription is already reviewed");
        }
        for (PrescriptionRules.Line line : decision.lines()) {
            uploads.insertLine(
                    id, line.productId(), names.getOrDefault(line.productId(), line.productId()), line.qty());
        }
        events.publishEvent(PushCopy.prescriptionVerified(upload.accountId(), id));
        return detail(uploads.find(id).orElseThrow(PrescriptionService::missing));
    }

    private PrescriptionStore.UploadRow owned(AccountPrincipal actor, UUID id) {
        PrescriptionStore.UploadRow upload = uploads.find(id).orElseThrow(PrescriptionService::missing);
        if (!upload.accountId().equals(actor.id())) {
            throw missing();
        }
        return upload;
    }

    private DocumentStore.Stored open(PrescriptionStore.UploadRow upload) {
        return documents.get(upload.objectKey()).orElseThrow(PrescriptionService::missing);
    }

    private PrescriptionViews.Detail detail(PrescriptionStore.UploadRow upload) {
        List<PrescriptionViews.Line> lines = new ArrayList<>();
        for (PrescriptionStore.LineRow line : uploads.lines(upload.id())) {
            lines.add(new PrescriptionViews.Line(line.productId(), line.name(), line.qty()));
        }
        return new PrescriptionViews.Detail(
                upload.id(),
                upload.accountId(),
                upload.customerPhone(),
                upload.fileName(),
                upload.contentType(),
                upload.status(),
                upload.rejectionReason(),
                upload.createdAt(),
                upload.reviewedAt(),
                lines);
    }

    private List<PrescriptionViews.Summary> summaries(List<PrescriptionStore.UploadRow> rows) {
        List<PrescriptionViews.Summary> summaries = new ArrayList<>();
        for (PrescriptionStore.UploadRow row : rows) {
            summaries.add(new PrescriptionViews.Summary(
                    row.id(),
                    row.customerPhone(),
                    row.fileName(),
                    row.contentType(),
                    row.status(),
                    row.createdAt(),
                    row.reviewedAt()));
        }
        return summaries;
    }

    private static void addMedicine(
            List<PrescriptionViews.Medicine> medicines,
            Set<String> available,
            String productId,
            String displayName,
            String productName) {
        if (productId == null || !available.contains(productId) || medicines.size() >= 20) {
            return;
        }
        medicines.add(new PrescriptionViews.Medicine(productId, label(displayName, productName, productId)));
    }

    private static Map<String, String> names(CatalogStore.Found found) {
        Map<String, String> names = new HashMap<>();
        for (CatalogDocuments.DrugDetail drug : found.drug()) {
            names.put(drug.productId(), label(drug.displayName(), drug.productName(), drug.productId()));
        }
        for (CatalogDocuments.FmcgDetail fmcg : found.fmcg()) {
            names.put(fmcg.productId(), label(fmcg.displayName(), fmcg.productName(), fmcg.productId()));
        }
        return names;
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

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw bad("Choose a prescription file");
        }
    }

    private static void requireCustomer(AccountPrincipal actor) {
        if (!CustomerAccess.allowed(actor)) {
            throw forbidden();
        }
    }

    private static void requireReviewer(AccountPrincipal actor) {
        if (actor == null) {
            throw forbidden();
        }
        if (Access.platform(actor.accountType(), actor.disabled(), actor.subtypes(), "pharmacist")) {
            return;
        }
        if (Access.pharmacyMember(
                actor.accountType(),
                actor.disabled(),
                actor.pharmacyRole(),
                actor.pharmacyId(),
                actor.pharmacyId(),
                actor.verificationStatus())) {
            return;
        }
        throw forbidden();
    }

    private static ApiProblem missing() {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Prescription was not found");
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
