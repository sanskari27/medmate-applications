package in.medmate.pharmacy.application.prescriptions;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.cart.CartQuote.Cart;
import in.medmate.pharmacy.application.cart.CartService;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.application.notifications.Notice;
import in.medmate.pharmacy.application.notifications.ports.Notices;
import in.medmate.pharmacy.domain.cart.CartRules.Item;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.notifications.Audience;
import in.medmate.pharmacy.domain.prescriptions.Invalid;
import in.medmate.pharmacy.domain.prescriptions.MedicineRequest;
import in.medmate.pharmacy.domain.prescriptions.MedicineRequestRules;
import in.medmate.pharmacy.domain.prescriptions.MedicineRequestRules.Draft;
import in.medmate.pharmacy.domain.prescriptions.MedicineRequestRules.RequestDecision;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionLine;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules.Chosen;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules.UploadDecision;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.prescriptions.MedicineRequestRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrescriptionService {

  private final PrescriptionUploadRepository uploads;
  private final PrescriptionUploadPageRepository pages;
  private final PrescriptionLineRepository lines;
  private final MedicineRequestRepository requests;
  private final AccountRepository accounts;
  private final DeliveryAddressRepository addresses;
  private final CatalogProductService catalog;
  private final InventoryBatchRepository batches;
  private final CartService cart;
  private final DocumentStore documents;
  private final UploadSwap swap;
  private final PrescriptionWrites writes;
  private final Notices notices;
  private final AppClock clock;

  public PrescriptionService(
      PrescriptionUploadRepository uploads,
      PrescriptionUploadPageRepository pages,
      PrescriptionLineRepository lines,
      MedicineRequestRepository requests,
      AccountRepository accounts,
      DeliveryAddressRepository addresses,
      CatalogProductService catalog,
      InventoryBatchRepository batches,
      CartService cart,
      DocumentStore documents,
      UploadSwap swap,
      PrescriptionWrites writes,
      Notices notices,
      AppClock clock) {
    this.uploads = uploads;
    this.pages = pages;
    this.lines = lines;
    this.requests = requests;
    this.accounts = accounts;
    this.addresses = addresses;
    this.catalog = catalog;
    this.batches = batches;
    this.cart = cart;
    this.documents = documents;
    this.swap = swap;
    this.writes = writes;
    this.notices = notices;
    this.clock = clock;
  }

  public UploadDetail upload(byte[] body, String originalName) {
    return upload(List.of(new IncomingFile(body, originalName)));
  }

  public UploadDetail upload(List<IncomingFile> files) {
    UUID accountId = customer();
    if (files == null || files.isEmpty()) {
      throw ApiException.badRequest(PrescriptionRules.CHOOSE);
    }
    if (files.size() > PrescriptionRules.MAX_PAGES) {
      throw ApiException.badRequest(PrescriptionRules.TOO_MANY_FILES);
    }
    UUID id = UUID.randomUUID();
    List<String> keys = new ArrayList<>();
    List<PrescriptionUploadPage> stored = new ArrayList<>();
    String firstName = null;
    String firstType = null;
    String firstKey = null;
    try {
      for (int page = 0; page < files.size(); page++) {
        IncomingFile file = files.get(page);
        String type = check(() -> PrescriptionRules.type(file.body()));
        String name = PrescriptionRules.fileName(file.originalName());
        String key =
            documents.put(
                PrescriptionRules.FILES,
                PrescriptionRules.slot(accountId, id, page),
                file.body(),
                type);
        keys.add(key);
        stored.add(PrescriptionUploadPage.of(id, page, name, type, key));
        if (page == 0) {
          firstName = name;
          firstType = type;
          firstKey = key;
        }
      }
      PrescriptionUpload row =
          PrescriptionUpload.pending(
              id, accountId, firstName, firstType, firstKey, clock.instant());
      writes.insert(row, stored);
      return uploadDetail(row, List.of(), phone(accountId), stored);
    } catch (RuntimeException ex) {
      swap.deletePrevious(keys);
      throw ex;
    }
  }

  @Transactional(readOnly = true)
  public UploadList listOwnUploads() {
    UUID accountId = customer();
    return uploadList(uploads.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId));
  }

  @Transactional(readOnly = true)
  public UploadDetail ownUpload(UUID id) {
    UUID accountId = customer();
    PrescriptionUpload row =
        uploads.findByIdAndAccountId(id, accountId).orElseThrow(PrescriptionService::missingUpload);
    return uploadDetail(
        row,
        lines.findByUploadIdOrderByNameAscIdAsc(id),
        phone(accountId),
        pages.findByUploadIdOrderByPageIndexAsc(id));
  }

  @Transactional(readOnly = true)
  public FileDownload file(UUID id) {
    return file(id, 0);
  }

  @Transactional(readOnly = true)
  public FileDownload file(UUID id, int page) {
    Principal actor = CurrentPrincipal.require();
    PrescriptionUpload row = uploads.findById(id).orElseThrow(PrescriptionService::missingUpload);
    if (!PrescriptionRules.mayRead(actor, row.getAccountId())) {
      if (actor.kind() == AccountKind.CUSTOMER) {
        throw missingUpload();
      }
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    if (page < 0 || page >= PrescriptionRules.MAX_PAGES) {
      throw missingUpload();
    }
    PrescriptionUploadPage stored = pages.findByUploadIdAndPageIndex(id, page).orElse(null);
    String key;
    String type;
    if (stored == null) {
      if (page != 0) {
        throw missingUpload();
      }
      key = row.getObjectKey();
      type = row.getContentType();
    } else {
      key = stored.getObjectKey();
      type = stored.getContentType();
    }
    byte[] body = documents.get(key).orElseThrow(PrescriptionService::missingUpload);
    return new FileDownload(body, type);
  }

  @Transactional
  public Cart addUpload(UUID id) {
    UUID accountId = customer();
    PrescriptionUpload row =
        uploads.findByIdAndAccountId(id, accountId).orElseThrow(PrescriptionService::missingUpload);
    if (!PrescriptionRules.current(
        "approved", row.getStatus(), row.getExpiresOn(), clock.today())) {
      throw ApiException.badRequest(PrescriptionRules.NOT_APPROVED);
    }
    List<PrescriptionLine> stored = lines.findByUploadIdOrderByNameAscIdAsc(id);
    if (stored.isEmpty()) {
      throw ApiException.badRequest(PrescriptionRules.NO_MEDICINES);
    }
    List<Item> items = new ArrayList<>();
    for (PrescriptionLine line : stored) {
      items.add(new Item(line.getProductId(), line.getQty()));
    }
    return cart.addLines(items, id);
  }

  @Transactional(readOnly = true)
  public UploadList listUploads(String status) {
    reviewer();
    String filter =
        check(() -> PrescriptionRules.status(status, "pending", "approved", "rejected"));
    List<PrescriptionUpload> rows =
        filter == null
            ? uploads.findTop100ByOrderByCreatedAtDescIdDesc()
            : uploads.findTop100ByStatusOrderByCreatedAtDescIdDesc(filter);
    return uploadList(rows);
  }

  @Transactional
  public UploadDetail decideUpload(UUID id, JsonNode body) {
    Principal actor = reviewer();
    UploadDecision decision = check(() -> PrescriptionRules.decision(body, clock.today()));
    PrescriptionUpload row = uploads.lock(id).orElseThrow(PrescriptionService::missingUpload);
    if (!"pending".equals(row.getStatus())) {
      throw ApiException.conflict(PrescriptionRules.ALREADY);
    }
    List<PrescriptionLine> stored = List.of();
    if (decision.approve()) {
      stored = bind(row, decision, actor.accountId());
    } else {
      row.reject(actor.accountId(), clock.instant(), decision.reason());
    }
    uploads.saveAndFlush(row);
    notifyCustomer(
        row.getAccountId(),
        "prescription",
        "approved".equals(row.getStatus()) ? "Prescription verified" : "Prescription not verified",
        "approved".equals(row.getStatus())
            ? "Your prescription was verified."
            : row.getRejectionReason(),
        row.getId());
    return uploadDetail(
        row, stored, phone(row.getAccountId()), pages.findByUploadIdOrderByPageIndexAsc(id));
  }

  @Transactional
  public RequestDetail createRequest(JsonNode body) {
    UUID accountId = customer();
    Draft draft = check(() -> MedicineRequestRules.draft(body, clock.instant()));
    if (draft.uploadId() != null
        && uploads.findByIdAndAccountId(draft.uploadId(), accountId).isEmpty()) {
      throw ApiException.badRequest(PrescriptionRules.NOT_FOUND);
    }
    DeliveryAddress address =
        addresses
            .findByIdAndAccountId(draft.addressId(), accountId)
            .orElseThrow(() -> ApiException.badRequest(MedicineRequestRules.ADDRESS));
    MedicineRequest row =
        requests.save(
            MedicineRequest.pending(
                accountId,
                draft,
                MedicineRequestRules.addressLine(
                    address.getLabel(), address.getLine1(), address.getLine2(), address.getCity()),
                clock.instant()));
    return requestDetail(row, phone(accountId));
  }

  @Transactional(readOnly = true)
  public RequestList listOwnRequests() {
    UUID accountId = customer();
    return requestList(requests.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId));
  }

  @Transactional
  public RequestDetail cancelRequest(UUID id) {
    UUID accountId = customer();
    MedicineRequest row = requests.lock(id).orElseThrow(PrescriptionService::missingRequest);
    if (!accountId.equals(row.getAccountId())) {
      throw missingRequest();
    }
    if (!"pending".equals(row.getStatus())) {
      throw ApiException.badRequest(MedicineRequestRules.CLOSED);
    }
    row.cancel();
    return requestDetail(row, phone(accountId));
  }

  @Transactional
  public Cart addRequest(UUID id) {
    UUID accountId = customer();
    MedicineRequest row =
        requests
            .findByIdAndAccountId(id, accountId)
            .orElseThrow(PrescriptionService::missingRequest);
    if (!PrescriptionRules.current(
        "completed", row.getStatus(), row.getExpiresOn(), clock.today())) {
      throw ApiException.badRequest(MedicineRequestRules.NOT_COMPLETED);
    }
    return cart.addLines(List.of(new Item(row.getProductId(), row.getQty())), null);
  }

  @Transactional(readOnly = true)
  public RequestList listRequests(String status) {
    reviewer();
    String filter = check(() -> MedicineRequestRules.status(status));
    List<MedicineRequest> rows =
        filter == null
            ? requests.findTop100ByOrderByCreatedAtDescIdDesc()
            : requests.findTop100ByStatusOrderByCreatedAtDescIdDesc(filter);
    return requestList(rows);
  }

  @Transactional
  public RequestDetail decideRequest(UUID id, JsonNode body) {
    Principal actor = reviewer();
    RequestDecision decision = check(() -> MedicineRequestRules.decision(body, clock.today()));
    MedicineRequest row = requests.lock(id).orElseThrow(PrescriptionService::missingRequest);
    if (!"pending".equals(row.getStatus())) {
      throw ApiException.badRequest(MedicineRequestRules.ALREADY);
    }
    if (decision.complete()) {
      PublicProducts found = catalog.many(decision.productId());
      String name = named(found, decision.productId());
      requireStock(List.of(decision.productId()));
      row.complete(
          actor.accountId(), clock.instant(), decision.productId(), name, decision.expiresOn());
    } else {
      row.reject(actor.accountId(), clock.instant(), decision.reason());
    }
    requests.saveAndFlush(row);
    notifyCustomer(
        row.getAccountId(),
        "medicine_request",
        "completed".equals(row.getStatus()) ? "Medicine is available" : "Medicine request update",
        "completed".equals(row.getStatus())
            ? "Your medicine request was completed."
            : row.getRejectionReason(),
        row.getId());
    return requestDetail(row, phone(row.getAccountId()));
  }

  public record LineView(String productId, String name, int qty) {}

  public record IncomingFile(byte[] body, String originalName) {}

  public record PageView(int index, String fileName, String contentType) {}

  public record UploadDetail(
      UUID id,
      UUID accountId,
      String customerPhone,
      String fileName,
      String contentType,
      String status,
      String rejectionReason,
      LocalDate expiresOn,
      Instant createdAt,
      Instant reviewedAt,
      List<LineView> lines,
      List<PageView> pages) {}

  public record UploadSummary(
      UUID id,
      String customerPhone,
      String fileName,
      String contentType,
      String status,
      Instant createdAt,
      Instant reviewedAt,
      List<PageView> pages) {}

  public record UploadList(List<UploadSummary> uploads) {}

  public record FileDownload(byte[] body, String contentType) {}

  public record RequestDetail(
      UUID id,
      UUID accountId,
      String customerPhone,
      String name,
      String details,
      int qty,
      String prescription,
      UUID prescriptionUploadId,
      String timing,
      Instant neededAt,
      UUID addressId,
      String addressLine,
      String phone,
      String note,
      String status,
      String rejectionReason,
      String productId,
      String productName,
      LocalDate expiresOn,
      Instant createdAt,
      Instant reviewedAt) {}

  public record RequestSummary(
      UUID id,
      String customerPhone,
      String name,
      int qty,
      String prescription,
      String timing,
      Instant neededAt,
      String status,
      Instant createdAt,
      Instant reviewedAt) {}

  public record RequestList(List<RequestSummary> requests) {}

  private List<PrescriptionLine> bind(
      PrescriptionUpload row, UploadDecision decision, UUID reviewerId) {
    List<String> ids = new ArrayList<>();
    for (Chosen line : decision.lines()) {
      ids.add(line.productId());
    }
    PublicProducts found = catalog.many(String.join(",", ids));
    if (!found.missing().isEmpty()) {
      throw ApiException.badRequest(PrescriptionRules.CATALOG);
    }
    requireStock(ids);
    row.approve(reviewerId, clock.instant(), decision.expiresOn());
    List<PrescriptionLine> stored = new ArrayList<>();
    for (Chosen line : decision.lines()) {
      stored.add(
          lines.save(
              PrescriptionLine.create(
                  row.getId(), line.productId(), named(found, line.productId()), line.qty())));
    }
    return stored;
  }

  private String named(PublicProducts found, String id) {
    if (found.missing().contains(id)) {
      throw ApiException.badRequest(PrescriptionRules.CATALOG);
    }
    String name = label(found, id);
    if (name == null) {
      throw ApiException.badRequest(PrescriptionRules.CATALOG);
    }
    return name;
  }

  private void requireStock(List<String> ids) {
    Set<String> available = new HashSet<>(batches.stocked(ids, clock.month().toString()));
    for (String id : ids) {
      if (!available.contains(id)) {
        throw ApiException.badRequest(PrescriptionRules.STOCK);
      }
    }
  }

  private static String label(PublicProducts found, String id) {
    for (DrugPublic drug : found.drug()) {
      if (id.equals(drug.productId())) {
        return PrescriptionRules.medicineName(drug.displayName(), drug.productName(), id);
      }
    }
    for (FmcgPublic row : found.fmcg()) {
      if (id.equals(row.productId())) {
        return PrescriptionRules.medicineName(row.displayName(), row.productName(), id);
      }
    }
    return null;
  }

  private UploadList uploadList(List<PrescriptionUpload> rows) {
    Map<UUID, String> phones = phones(uploadIds(rows));
    Map<UUID, List<PrescriptionUploadPage>> stored = pagesByUpload(rows);
    List<UploadSummary> views = new ArrayList<>();
    for (PrescriptionUpload row : rows) {
      views.add(
          new UploadSummary(
              row.getId(),
              phones.get(row.getAccountId()),
              row.getFileName(),
              row.getContentType(),
              row.getStatus(),
              row.getCreatedAt(),
              row.getReviewedAt(),
              pageViews(row, stored.getOrDefault(row.getId(), List.of()))));
    }
    return new UploadList(views);
  }

  private Map<UUID, List<PrescriptionUploadPage>> pagesByUpload(List<PrescriptionUpload> rows) {
    Map<UUID, List<PrescriptionUploadPage>> stored = new HashMap<>();
    if (rows.isEmpty()) {
      return stored;
    }
    List<UUID> ids = new ArrayList<>();
    for (PrescriptionUpload row : rows) {
      ids.add(row.getId());
    }
    for (PrescriptionUploadPage page : pages.findByUploadIdIn(ids)) {
      stored.computeIfAbsent(page.getUploadId(), key -> new ArrayList<>()).add(page);
    }
    return stored;
  }

  private static List<PageView> pageViews(
      PrescriptionUpload row, List<PrescriptionUploadPage> stored) {
    List<PageView> views = new ArrayList<>();
    if (stored.isEmpty()) {
      views.add(new PageView(0, row.getFileName(), row.getContentType()));
      return views;
    }
    List<PrescriptionUploadPage> ordered = new ArrayList<>(stored);
    ordered.sort((left, right) -> Integer.compare(left.getPageIndex(), right.getPageIndex()));
    for (PrescriptionUploadPage page : ordered) {
      views.add(new PageView(page.getPageIndex(), page.getFileName(), page.getContentType()));
    }
    return views;
  }

  private static List<UUID> uploadIds(List<PrescriptionUpload> rows) {
    List<UUID> ids = new ArrayList<>();
    for (PrescriptionUpload row : rows) {
      ids.add(row.getAccountId());
    }
    return ids;
  }

  private RequestList requestList(List<MedicineRequest> rows) {
    Map<UUID, String> phones = phones(requestIds(rows));
    List<RequestSummary> views = new ArrayList<>();
    for (MedicineRequest row : rows) {
      views.add(
          new RequestSummary(
              row.getId(),
              phones.get(row.getAccountId()),
              row.getName(),
              row.getQty(),
              row.getPrescription(),
              row.getTiming(),
              row.getNeededAt(),
              row.getStatus(),
              row.getCreatedAt(),
              row.getReviewedAt()));
    }
    return new RequestList(views);
  }

  private static List<UUID> requestIds(List<MedicineRequest> rows) {
    List<UUID> ids = new ArrayList<>();
    for (MedicineRequest row : rows) {
      ids.add(row.getAccountId());
    }
    return ids;
  }

  private Map<UUID, String> phones(List<UUID> ids) {
    Map<UUID, String> phones = new HashMap<>();
    for (Account account : accounts.findAllById(ids)) {
      phones.put(account.getId(), account.getPhone());
    }
    return phones;
  }

  private String phone(UUID accountId) {
    return accounts.findById(accountId).map(Account::getPhone).orElse(null);
  }

  private static UploadDetail uploadDetail(
      PrescriptionUpload row,
      List<PrescriptionLine> stored,
      String phone,
      List<PrescriptionUploadPage> files) {
    List<LineView> views = new ArrayList<>();
    for (PrescriptionLine line : stored) {
      views.add(new LineView(line.getProductId(), line.getName(), line.getQty()));
    }
    return new UploadDetail(
        row.getId(),
        row.getAccountId(),
        phone,
        row.getFileName(),
        row.getContentType(),
        row.getStatus(),
        row.getRejectionReason(),
        row.getExpiresOn(),
        row.getCreatedAt(),
        row.getReviewedAt(),
        views,
        pageViews(row, files));
  }

  private static RequestDetail requestDetail(MedicineRequest row, String customerPhone) {
    return new RequestDetail(
        row.getId(),
        row.getAccountId(),
        customerPhone,
        row.getName(),
        row.getDetails(),
        row.getQty(),
        row.getPrescription(),
        row.getPrescriptionUploadId(),
        row.getTiming(),
        row.getNeededAt(),
        row.getAddressId(),
        row.getAddressLine(),
        row.getPhone(),
        row.getNote(),
        row.getStatus(),
        row.getRejectionReason(),
        row.getProductId(),
        row.getProductName(),
        row.getExpiresOn(),
        row.getCreatedAt(),
        row.getReviewedAt());
  }

  private void notifyCustomer(
      UUID accountId, String type, String title, String body, UUID subjectId) {
    notices.send(new Notice(accountId, Audience.CUSTOMER, type, title, body, subjectId.toString()));
  }

  private UUID customer() {
    Principal actor = CurrentPrincipal.require();
    if (!CustomerAccess.customer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor.accountId();
  }

  private Principal reviewer() {
    Principal actor = CurrentPrincipal.require();
    if (!PrescriptionRules.reviewer(actor)) {
      throw ApiException.forbidden(CustomerAccess.DENIED);
    }
    return actor;
  }

  private static ApiException missingUpload() {
    return ApiException.notFound(PrescriptionRules.NOT_FOUND);
  }

  private static ApiException missingRequest() {
    return ApiException.notFound(MedicineRequestRules.NOT_FOUND);
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
