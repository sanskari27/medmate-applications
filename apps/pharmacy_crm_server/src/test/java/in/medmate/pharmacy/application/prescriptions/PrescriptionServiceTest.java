package in.medmate.pharmacy.application.prescriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.audit.StaffAudit;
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
import in.medmate.pharmacy.application.privacy.HealthAccessLog;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.cart.CartRules.Item;
import in.medmate.pharmacy.domain.customer.CustomerAccess;
import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.prescriptions.MedicineRequest;
import in.medmate.pharmacy.domain.prescriptions.MedicineRequestRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionLine;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionRules;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUpload;
import in.medmate.pharmacy.domain.prescriptions.PrescriptionUploadPage;
import in.medmate.pharmacy.persistence.customer.DeliveryAddressRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.prescriptions.MedicineRequestRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionLineRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadPageRepository;
import in.medmate.pharmacy.persistence.prescriptions.PrescriptionUploadRepository;
import in.medmate.pharmacy.persistence.privacy.HealthAccessRepository;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class PrescriptionServiceTest {
  private final StaffAudit audit = mock(StaffAudit.class);

  private static final Instant NOW = Instant.parse("2026-12-13T04:30:00Z");
  private static final LocalDate TODAY = LocalDate.parse("2026-12-13");
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final byte[] PDF = "%PDF-1.4".getBytes();

  private final PrescriptionUploadRepository uploads = mock(PrescriptionUploadRepository.class);
  private final PrescriptionUploadPageRepository pages =
      mock(PrescriptionUploadPageRepository.class);
  private final PrescriptionLineRepository lines = mock(PrescriptionLineRepository.class);
  private final MedicineRequestRepository requests = mock(MedicineRequestRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final DeliveryAddressRepository addresses = mock(DeliveryAddressRepository.class);
  private final CatalogProductService catalog = mock(CatalogProductService.class);
  private final InventoryBatchRepository batches = mock(InventoryBatchRepository.class);
  private final CartService cart = mock(CartService.class);
  private final DocumentStore documents = mock(DocumentStore.class);
  private final HealthAccessRepository opened = mock(HealthAccessRepository.class);
  private final HealthAccessLog access =
      new HealthAccessLog(opened, new AppClock(java.time.Clock.systemUTC()));
  private final UploadSwap swap = mock(UploadSwap.class);
  private final PrescriptionWrites writes = mock(PrescriptionWrites.class);
  private final Notices notices = mock(Notices.class);
  private final AppClock clock = new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")));
  private final PrescriptionService service =
      new PrescriptionService(
          uploads,
          pages,
          lines,
          requests,
          accounts,
          addresses,
          catalog,
          batches,
          cart,
          documents,
          new PrescriptionFiles(uploads, pages, documents, access),
          swap,
          writes,
          notices,
          clock,
          access,
          audit);
  private final UUID accountId = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
  private final UUID otherId = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
  private final Account account = new Account(accountId, "+919000000000", "customer", null, NOW);

  @BeforeEach
  void signIn() {
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
    when(accounts.findById(accountId)).thenReturn(Optional.of(account));
    when(accounts.findAllById(any())).thenReturn(List.of(account));
    when(documents.put(any(), any(), any(), any())).thenReturn("object-key");
    when(documents.get("object-key")).thenReturn(Optional.of(PDF));
    when(lines.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(lines.findByUploadIdOrderByNameAscIdAsc(any())).thenReturn(List.of());
    when(pages.findByUploadIdOrderByPageIndexAsc(any())).thenReturn(List.of());
    when(pages.findByUploadIdIn(any())).thenReturn(List.of());
    when(pages.findByUploadIdAndPageIndex(any(), eq(0))).thenReturn(Optional.empty());
    when(uploads.findAll(any(Pageable.class))).thenReturn(Page.empty());
    when(uploads.findByStatus(any(), any())).thenReturn(Page.empty());
    when(uploads.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(any())).thenReturn(List.of());
    when(requests.findAll(any(Pageable.class))).thenReturn(Page.empty());
    when(requests.findByStatus(any(), any())).thenReturn(Page.empty());
    when(requests.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(any())).thenReturn(List.of());
    when(requests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    when(batches.stocked(any(), any())).thenReturn(List.of("DRUG1", "FMCG1"));
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void aCustomerCanUploadTwentyPrescriptionsADay() {
    customer();
    when(uploads.countByAccountIdAndCreatedAtAfter(any(), any())).thenReturn(20L);
    assertThatThrownBy(() -> service.upload(PDF, "rx.pdf"))
        .hasMessage("You can upload 20 prescriptions a day. Try again tomorrow");
  }

  @Test
  void staffListsArePagedAndOnlyPendingWorkIsOldestFirst() {
    pharmacist();
    when(uploads.findByStatus(any(), any())).thenReturn(Page.empty());
    var page = service.listUploads("pending", "3", "10");
    assertThat(page.page()).isEqualTo(3);
    assertThat(page.size()).isEqualTo(10);
    service.listUploads("approved", null, null);
    ArgumentCaptor<Pageable> asked = ArgumentCaptor.forClass(Pageable.class);
    verify(uploads, times(2)).findByStatus(any(), asked.capture());
    assertThat(asked.getAllValues().get(0).getSort()).isEqualTo(Sort.by("createdAt", "id"));
    assertThat(asked.getAllValues().get(1).getSort())
        .isEqualTo(Sort.by("createdAt", "id").descending());
    assertThatThrownBy(() -> service.listUploads(null, "1", "101")).hasMessage("Page is not valid");
    assertThatThrownBy(() -> service.listRequests(null, "0", null)).hasMessage("Page is not valid");
  }

  @Test
  void staffReadOneUploadOrRequestAndAMissingOneIsNotFound() {
    UUID missing = UUID.randomUUID();
    MedicineRequest row = openRequest();
    when(requests.findById(row.getId())).thenReturn(Optional.of(row));
    PrescriptionUpload upload =
        PrescriptionUpload.pending(missing, accountId, "rx.pdf", "application/pdf", "k", NOW);
    customer();
    assertThatThrownBy(() -> service.staffUpload(missing)).hasMessage(CustomerAccess.DENIED);
    assertThatThrownBy(() -> service.staffRequest(missing)).hasMessage(CustomerAccess.DENIED);
    pharmacist();
    assertThatThrownBy(() -> service.staffUpload(missing)).hasMessage(PrescriptionRules.NOT_FOUND);
    assertThatThrownBy(() -> service.staffRequest(missing))
        .hasMessage(MedicineRequestRules.NOT_FOUND);
    when(uploads.findById(missing)).thenReturn(Optional.of(upload));
    assertThat(service.staffUpload(missing).status()).isEqualTo("pending");
    assertThat(service.staffRequest(row.getId()).id()).isEqualTo(row.getId());
  }

  @Test
  void customerAndReviewerAreRequired() {
    CurrentPrincipal.clear();
    assertThatThrownBy(() -> service.listOwnUploads())
        .isInstanceOf(ApiException.class)
        .hasMessage("Sign in to continue.");
    CurrentPrincipal.set(new Principal(accountId, AccountKind.PHARMACY_OWNER, UUID.randomUUID()));
    assertThatThrownBy(() -> service.upload(PDF, "rx.pdf"))
        .isInstanceOf(ApiException.class)
        .hasMessage(CustomerAccess.DENIED);
    assertThatThrownBy(() -> service.listUploads(null, null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage(CustomerAccess.DENIED);
    pharmacist();
    assertThat(service.listUploads(null, null, null).uploads()).isEmpty();
    assertThat(service.listUploads("pending", null, null).uploads()).isEmpty();
    assertThatThrownBy(() -> service.listUploads("held", null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage(PrescriptionRules.STATUS);
    assertThat(service.listRequests(" ", null, null).requests()).isEmpty();
    assertThatThrownBy(() -> service.listRequests("held", null, null))
        .isInstanceOf(ApiException.class)
        .hasMessage(PrescriptionRules.STATUS);
  }

  @Test
  void uploadStoresTheSniffedTypeAndDeletesTheKeyWhenTheInsertFails() {
    when(accounts.findById(accountId)).thenReturn(Optional.empty());
    var saved = service.upload(PDF, "dir/rx.pdf");
    assertThat(saved.fileName()).isEqualTo("rx.pdf");
    assertThat(saved.contentType()).isEqualTo("application/pdf");
    assertThat(saved.status()).isEqualTo("pending");
    assertThat(saved.customerPhone()).isNull();
    assertThat(saved.lines()).isEmpty();
    verify(writes).insert(any(), any());
    verify(swap, never()).deletePrevious(any());
    doThrow(new IllegalStateException("down")).when(writes).insert(any(), any());
    assertThatThrownBy(() -> service.upload(PDF, "rx.pdf"))
        .isInstanceOf(IllegalStateException.class);
    verify(swap).deletePrevious(List.of("object-key"));
    assertThatThrownBy(() -> service.upload("hi".getBytes(), "a.txt"))
        .isInstanceOf(ApiException.class)
        .hasMessage(PrescriptionRules.TYPE);
    assertThatThrownBy(() -> service.upload(List.of())).hasMessage(PrescriptionRules.CHOOSE);
    assertThatThrownBy(() -> service.upload((List<PrescriptionService.IncomingFile>) null))
        .hasMessage(PrescriptionRules.CHOOSE);
    List<PrescriptionService.IncomingFile> many = new java.util.ArrayList<>();
    for (int i = 0; i < 11; i++) {
      many.add(new PrescriptionService.IncomingFile(PDF, "rx.pdf"));
    }
    assertThatThrownBy(() -> service.upload(many)).hasMessage(PrescriptionRules.TOO_MANY_FILES);
    org.mockito.Mockito.reset(writes);
    when(documents.put(any(), any(), any(), any())).thenReturn("object-key", "object-key-1");
    var both =
        service.upload(
            List.of(
                new PrescriptionService.IncomingFile(PDF, "a.pdf"),
                new PrescriptionService.IncomingFile(PDF, "b.pdf")));
    assertThat(both.pages()).hasSize(2);
  }

  @Test
  void listsAndReadsTheCustomersUpload() {
    PrescriptionUpload row = pending();
    when(uploads.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId)).thenReturn(List.of());
    assertThat(service.listOwnUploads().uploads()).isEmpty();
    when(uploads.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId))
        .thenReturn(List.of(row));
    when(accounts.findAllById(any())).thenReturn(List.of());
    assertThat(service.listOwnUploads().uploads().get(0).customerPhone()).isNull();
    when(accounts.findAllById(any())).thenReturn(List.of(account));
    assertThat(service.listOwnUploads().uploads().get(0).customerPhone())
        .isEqualTo("+919000000000");
    when(uploads.findByIdAndAccountId(row.getId(), accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.ownUpload(row.getId()))
        .isInstanceOf(ApiException.class)
        .hasMessage(PrescriptionRules.NOT_FOUND);
    when(uploads.findByIdAndAccountId(row.getId(), accountId)).thenReturn(Optional.of(row));
    when(lines.findByUploadIdOrderByNameAscIdAsc(row.getId()))
        .thenReturn(List.of(PrescriptionLine.create(row.getId(), "DRUG1", "Crocin", 2)));
    var detail = service.ownUpload(row.getId());
    assertThat(detail.lines())
        .containsExactly(new PrescriptionService.LineView("DRUG1", "Crocin", 2));
  }

  @Test
  void fileIsOpenToTheOwnerAPharmacistAndAnAdmin() {
    PrescriptionUpload row = pending();
    when(uploads.findById(row.getId())).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.file(row.getId())).hasMessage(PrescriptionRules.NOT_FOUND);
    when(uploads.findById(row.getId())).thenReturn(Optional.of(row));
    assertThat(service.file(row.getId()).contentType()).isEqualTo("application/pdf");
    assertThat(service.file(row.getId()).body()).isEqualTo(PDF);
    when(documents.get("object-key")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.file(row.getId())).hasMessage(PrescriptionRules.NOT_FOUND);
    when(documents.get("object-key")).thenReturn(Optional.of(PDF));
    assertThatThrownBy(() -> service.file(row.getId(), 1)).hasMessage(PrescriptionRules.NOT_FOUND);
    assertThatThrownBy(() -> service.file(row.getId(), -1)).hasMessage(PrescriptionRules.NOT_FOUND);
    assertThatThrownBy(() -> service.file(row.getId(), 10)).hasMessage(PrescriptionRules.NOT_FOUND);
    PrescriptionUploadPage extra =
        PrescriptionUploadPage.of(row.getId(), 1, "b.pdf", "application/pdf", "page-1");
    when(pages.findByUploadIdAndPageIndex(row.getId(), 1)).thenReturn(Optional.of(extra));
    when(documents.get("page-1")).thenReturn(Optional.of(PDF));
    assertThat(service.file(row.getId(), 1).contentType()).isEqualTo("application/pdf");
    when(pages.findByUploadIdAndPageIndex(row.getId(), 0))
        .thenReturn(
            Optional.of(
                PrescriptionUploadPage.of(
                    row.getId(), 0, "rx.pdf", "application/pdf", "object-key")));
    assertThat(service.file(row.getId(), 0).body()).isEqualTo(PDF);
    when(pages.findByUploadIdIn(any()))
        .thenReturn(
            List.of(
                extra,
                PrescriptionUploadPage.of(
                    row.getId(), 0, "rx.pdf", "application/pdf", "object-key")));
    when(uploads.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId))
        .thenReturn(List.of(row));
    customer();
    assertThat(service.listOwnUploads().uploads().get(0).pages()).hasSize(2);
    when(documents.get("object-key")).thenReturn(Optional.of(PDF));
    CurrentPrincipal.set(new Principal(otherId, AccountKind.CUSTOMER, null));
    assertThatThrownBy(() -> service.file(row.getId())).hasMessage(PrescriptionRules.NOT_FOUND);
    CurrentPrincipal.set(
        new Principal(
            otherId,
            AccountKind.PHARMACY_OWNER,
            UUID.randomUUID(),
            false,
            false,
            "approved",
            List.of(),
            List.of()));
    assertThatThrownBy(() -> service.file(row.getId()))
        .isInstanceOf(ApiException.class)
        .hasMessage(CustomerAccess.DENIED);
    pharmacist();
    assertThat(service.file(row.getId()).body()).isEqualTo(PDF);
    CurrentPrincipal.set(new Principal(otherId, AccountKind.ADMIN, null));
    assertThat(service.file(row.getId()).contentType()).isEqualTo("application/pdf");
  }

  @Test
  void addUploadRequiresACurrentApprovalAndWritesLinesThroughTheCart() {
    PrescriptionUpload row = pending();
    Cart view = mock(Cart.class);
    when(cart.addLines(anyList(), eq(row.getId()))).thenReturn(view);
    when(uploads.findByIdAndAccountId(row.getId(), accountId)).thenReturn(Optional.of(row));
    assertThatThrownBy(() -> service.addUpload(row.getId()))
        .hasMessage(PrescriptionRules.NOT_APPROVED);
    row.approve(otherId, NOW, TODAY.minusDays(1));
    assertThatThrownBy(() -> service.addUpload(row.getId()))
        .hasMessage(PrescriptionRules.NOT_APPROVED);
    row.approve(otherId, NOW, TODAY);
    assertThatThrownBy(() -> service.addUpload(row.getId()))
        .hasMessage(PrescriptionRules.NO_MEDICINES);
    when(lines.findByUploadIdOrderByNameAscIdAsc(row.getId()))
        .thenReturn(List.of(PrescriptionLine.create(row.getId(), "DRUG1", "Crocin", 2)));
    assertThat(service.addUpload(row.getId())).isSameAs(view);
    when(uploads.findByIdAndAccountId(otherId, accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.addUpload(otherId)).hasMessage(PrescriptionRules.NOT_FOUND);
  }

  @Test
  void reviewerApprovesAStockedDrugAndRejectsTheRest() throws Exception {
    pharmacist();
    PrescriptionUpload row = pending();
    when(uploads.lock(row.getId())).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                service.decideUpload(
                    row.getId(), JSON.readTree("{\"decision\":\"reject\",\"reason\":\"blurry\"}")))
        .hasMessage(PrescriptionRules.NOT_FOUND);
    when(uploads.lock(row.getId())).thenReturn(Optional.of(row));
    var rejected =
        service.decideUpload(
            row.getId(), JSON.readTree("{\"decision\":\"reject\",\"reason\":\"blurry\"}"));
    assertThat(rejected.status()).isEqualTo("rejected");
    assertThat(rejected.rejectionReason()).isEqualTo("blurry");
    assertThat(row.getReviewerAccountId()).isEqualTo(otherId);
    assertThatThrownBy(
            () ->
                service.decideUpload(
                    row.getId(), JSON.readTree("{\"decision\":\"reject\",\"reason\":\"again\"}")))
        .hasMessage(PrescriptionRules.ALREADY);
    PrescriptionUpload fresh = pending();
    when(uploads.lock(fresh.getId())).thenReturn(Optional.of(fresh));
    when(catalog.many("DRUG1"))
        .thenReturn(
            new PublicProducts(
                List.of(drug("DRUG1", "  Crocin  ", "Tablet")), List.of(), List.of()));
    var approved =
        service.decideUpload(
            fresh.getId(),
            JSON.readTree(
                "{\"decision\":\"approve\",\"prescribedBy\":\"Dr Rao\",\"expiresOn\":\"2026-12-13\",\"lines\":[{\"productId\":\"DRUG1\",\"qty\":2}]}"));
    assertThat(approved.status()).isEqualTo("approved");
    ArgumentCaptor<AuditEntry> written = ArgumentCaptor.forClass(AuditEntry.class);
    verify(audit, atLeastOnce()).write(written.capture());
    assertThat(written.getValue())
        .extracting("action")
        .isEqualTo("clinical.upload_approve"); // 02 AC-2
    assertThat(approved.lines().get(0).name()).isEqualTo("Crocin");
    assertThat(fresh.getExpiresOn()).isEqualTo(TODAY);
    PrescriptionUpload fmcg = pending();
    when(uploads.lock(fmcg.getId())).thenReturn(Optional.of(fmcg));
    when(catalog.many("FMCG1"))
        .thenReturn(
            new PublicProducts(
                List.of(drug("OTHER", "Other", "Other")),
                List.of(fmcg("SKIP", "Skip", "Skip"), fmcg("FMCG1", "Soap", "Bar")),
                List.of()));
    var named =
        service.decideUpload(
            fmcg.getId(),
            JSON.readTree(
                "{\"decision\":\"approve\",\"prescribedBy\":\"Dr Rao\",\"expiresOn\":\"2026-12-20\",\"lines\":[{\"productId\":\"FMCG1\",\"qty\":1}]}"));
    assertThat(named.lines().get(0).name()).isEqualTo("Soap");
    PrescriptionUpload missing = pending();
    when(uploads.lock(missing.getId())).thenReturn(Optional.of(missing));
    when(catalog.many("GONE"))
        .thenReturn(new PublicProducts(List.of(), List.of(), List.of("GONE")));
    assertThatThrownBy(
            () ->
                service.decideUpload(
                    missing.getId(),
                    JSON.readTree(
                        "{\"decision\":\"approve\",\"prescribedBy\":\"Dr Rao\",\"expiresOn\":\"2026-12-20\",\"lines\":[{\"productId\":\"GONE\",\"qty\":1}]}")))
        .hasMessage(PrescriptionRules.CATALOG);
    verify(batches, never()).stocked(List.of("GONE"), "2026-12");
    PrescriptionUpload unstocked = pending();
    when(uploads.lock(unstocked.getId())).thenReturn(Optional.of(unstocked));
    when(catalog.many("DRUG1,FMCG1"))
        .thenReturn(
            new PublicProducts(
                List.of(drug("DRUG1", "Crocin", "Crocin")),
                List.of(fmcg("FMCG1", null, "Bar")),
                List.of()));
    when(batches.stocked(any(), eq("2026-12"))).thenReturn(List.of("DRUG1"));
    assertThatThrownBy(
            () ->
                service.decideUpload(
                    unstocked.getId(),
                    JSON.readTree(
                        "{\"decision\":\"approve\",\"prescribedBy\":\"Dr Rao\",\"expiresOn\":\"2026-12-20\",\"lines\":[{\"productId\":\"DRUG1\",\"qty\":1},{\"productId\":\"FMCG1\",\"qty\":1}]}")))
        .hasMessage(PrescriptionRules.STOCK);
    PrescriptionUpload unnamed = pending();
    when(uploads.lock(unnamed.getId())).thenReturn(Optional.of(unnamed));
    when(catalog.many("DRUG1"))
        .thenReturn(
            new PublicProducts(List.of(drug("OTHER", "Other", "Other")), List.of(), List.of()));
    when(batches.stocked(any(), any())).thenReturn(List.of("DRUG1"));
    assertThatThrownBy(
            () ->
                service.decideUpload(
                    unnamed.getId(),
                    JSON.readTree(
                        "{\"decision\":\"approve\",\"prescribedBy\":\"Dr Rao\",\"expiresOn\":\"2026-12-20\",\"lines\":[{\"productId\":\"DRUG1\",\"qty\":1}]}")))
        .hasMessage(PrescriptionRules.CATALOG);
    ArgumentCaptor<Notice> sent = ArgumentCaptor.forClass(Notice.class);
    verify(notices, atLeastOnce()).send(sent.capture());
    assertThat(sent.getAllValues())
        .extracting(Notice::title)
        .contains("Prescription not verified", "Prescription verified");
    assertThat(sent.getAllValues())
        .filteredOn(notice -> "Prescription not verified".equals(notice.title()))
        .extracting(Notice::body)
        .containsOnly("Open the app to see the reason.");
  }

  @Test
  void medicineRequestIsCreatedCancelledAndAddedWhenCompleted() throws Exception {
    UUID addressId = UUID.randomUUID();
    DeliveryAddress address = mock(DeliveryAddress.class);
    when(address.getLabel()).thenReturn("Home");
    when(address.getLine1()).thenReturn("12 Road");
    when(address.getLine2()).thenReturn("");
    when(address.getCity()).thenReturn("Bengaluru");
    when(addresses.findByIdAndAccountId(addressId, accountId)).thenReturn(Optional.of(address));
    var created =
        service.createRequest(
            JSON.readTree(
                "{\"name\":\"Example\",\"qty\":1,\"prescription\":\"unsure\",\"timing\":\"asap\",\"addressId\":\""
                    + addressId
                    + "\",\"phone\":\"9000000000\"}"));
    assertThat(created.status()).isEqualTo("pending");
    assertThat(created.addressLine()).isEqualTo("Home · 12 Road, Bengaluru");
    assertThat(created.customerPhone()).isEqualTo("+919000000000");
    assertThat(service.listOwnRequests().requests()).isEmpty();
    MedicineRequest stored = request(created.id());
    when(requests.findTop100ByAccountIdOrderByCreatedAtDescIdDesc(accountId))
        .thenReturn(List.of(stored));
    assertThat(service.listOwnRequests().requests()).hasSize(1);
    when(requests.lock(stored.getId())).thenReturn(Optional.of(stored));
    assertThat(service.cancelRequest(stored.getId()).status()).isEqualTo("cancelled");
    assertThatThrownBy(() -> service.cancelRequest(stored.getId()))
        .hasMessage(MedicineRequestRules.CLOSED);
    CurrentPrincipal.set(new Principal(otherId, AccountKind.CUSTOMER, null));
    when(accounts.findById(otherId)).thenReturn(Optional.of(account));
    assertThatThrownBy(() -> service.cancelRequest(stored.getId()))
        .hasMessage(MedicineRequestRules.NOT_FOUND);
    customer();
    when(requests.lock(otherId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.cancelRequest(otherId))
        .hasMessage(MedicineRequestRules.NOT_FOUND);
    when(addresses.findByIdAndAccountId(addressId, accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                service.createRequest(
                    JSON.readTree(
                        "{\"name\":\"Example\",\"qty\":1,\"prescription\":\"unsure\",\"timing\":\"asap\",\"addressId\":\""
                            + addressId
                            + "\",\"phone\":\"9000000000\"}")))
        .hasMessage(MedicineRequestRules.ADDRESS);
    when(addresses.findByIdAndAccountId(addressId, accountId)).thenReturn(Optional.of(address));
    when(uploads.findByIdAndAccountId(otherId, accountId)).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                service.createRequest(
                    JSON.readTree(
                        "{\"name\":\"Example\",\"qty\":1,\"prescription\":\"unsure\",\"prescriptionUploadId\":\""
                            + otherId
                            + "\",\"timing\":\"asap\",\"addressId\":\""
                            + addressId
                            + "\",\"phone\":\"9000000000\"}")))
        .hasMessage(PrescriptionRules.NOT_FOUND);
    when(uploads.findByIdAndAccountId(otherId, accountId)).thenReturn(Optional.of(pending()));
    var linked =
        service.createRequest(
            JSON.readTree(
                "{\"name\":\"Example\",\"qty\":1,\"prescription\":\"required\",\"prescriptionUploadId\":\""
                    + otherId
                    + "\",\"timing\":\"asap\",\"addressId\":\""
                    + addressId
                    + "\",\"phone\":\"9000000000\"}"));
    assertThat(linked.prescriptionUploadId()).isEqualTo(otherId);
  }

  @Test
  void reviewerCompletesARequestAndTheCustomerAddsIt() throws Exception {
    MedicineRequest row = openRequest();
    Cart view = mock(Cart.class);
    when(cart.addLines(anyList(), isNull())).thenReturn(view);
    when(requests.findByIdAndAccountId(row.getId(), accountId)).thenReturn(Optional.of(row));
    assertThatThrownBy(() -> service.addRequest(row.getId()))
        .hasMessage(MedicineRequestRules.NOT_COMPLETED);
    pharmacist();
    when(requests.lock(row.getId())).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                service.decideRequest(
                    row.getId(), JSON.readTree("{\"decision\":\"reject\",\"reason\":\"no\"}")))
        .hasMessage(MedicineRequestRules.NOT_FOUND);
    when(requests.lock(row.getId())).thenReturn(Optional.of(row));
    when(catalog.many("DRUG1"))
        .thenReturn(new PublicProducts(List.of(), List.of(fmcg("DRUG1", null, "  ")), List.of()));
    var completed =
        service.decideRequest(
            row.getId(),
            JSON.readTree(
                "{\"decision\":\"complete\",\"productId\":\"DRUG1\",\"expiresOn\":\"2026-12-20\"}"));
    assertThat(completed.productName()).isEqualTo("DRUG1");
    assertThat(row.getReviewerAccountId()).isEqualTo(otherId);
    assertThatThrownBy(
            () ->
                service.decideRequest(
                    row.getId(), JSON.readTree("{\"decision\":\"reject\",\"reason\":\"no\"}")))
        .hasMessage(MedicineRequestRules.ALREADY);
    customer();
    assertThat(service.addRequest(row.getId())).isSameAs(view);
    verify(cart).addLines(List.of(new Item("DRUG1", 1)), null);
    row.complete(otherId, NOW, "DRUG1", "Crocin", TODAY.minusDays(1));
    assertThatThrownBy(() -> service.addRequest(row.getId()))
        .hasMessage(MedicineRequestRules.NOT_COMPLETED);
    pharmacist();
    MedicineRequest rejected = openRequest();
    when(requests.lock(rejected.getId())).thenReturn(Optional.of(rejected));
    assertThat(
            service
                .decideRequest(
                    rejected.getId(), JSON.readTree("{\"decision\":\"reject\",\"reason\":\"no\"}"))
                .status())
        .isEqualTo("rejected");
    MedicineRequest gone = openRequest();
    when(requests.lock(gone.getId())).thenReturn(Optional.of(gone));
    when(catalog.many("GONE"))
        .thenReturn(new PublicProducts(List.of(), List.of(), List.of("GONE")));
    assertThatThrownBy(
            () ->
                service.decideRequest(
                    gone.getId(),
                    JSON.readTree(
                        "{\"decision\":\"complete\",\"productId\":\"GONE\",\"expiresOn\":\"2026-12-20\"}")))
        .hasMessage(PrescriptionRules.CATALOG);
    MedicineRequest shelf = openRequest();
    when(requests.lock(shelf.getId())).thenReturn(Optional.of(shelf));
    when(catalog.many("DRUG1")).thenReturn(new PublicProducts(List.of(), List.of(), List.of()));
    when(batches.stocked(any(), any())).thenReturn(List.of());
    assertThatThrownBy(
            () ->
                service.decideRequest(
                    shelf.getId(),
                    JSON.readTree(
                        "{\"decision\":\"complete\",\"productId\":\"DRUG1\",\"expiresOn\":\"2026-12-20\"}")))
        .hasMessage(PrescriptionRules.CATALOG);
    when(requests.findByIdAndAccountId(otherId, accountId)).thenReturn(Optional.empty());
    customer();
    assertThatThrownBy(() -> service.addRequest(otherId))
        .hasMessage(MedicineRequestRules.NOT_FOUND);
    pharmacist();
    when(requests.findByStatus(eq("pending"), any()))
        .thenReturn(new PageImpl<>(List.of(openRequest())));
    assertThat(service.listRequests("pending", null, null).requests()).hasSize(1);
    ArgumentCaptor<Notice> sent = ArgumentCaptor.forClass(Notice.class);
    verify(notices, atLeastOnce()).send(sent.capture());
    assertThat(sent.getAllValues())
        .extracting(Notice::title)
        .contains("Medicine is available", "Medicine request update");
    assertThat(sent.getAllValues())
        .filteredOn(notice -> "Medicine request update".equals(notice.title()))
        .extracting(Notice::body)
        .containsOnly("Open the app to see the reason.");
  }

  private PrescriptionUpload pending() {
    return PrescriptionUpload.pending(
        UUID.randomUUID(), accountId, "rx.pdf", "application/pdf", "object-key", NOW);
  }

  private MedicineRequest openRequest() {
    return MedicineRequest.pending(
        accountId,
        new MedicineRequestRules.Draft(
            "Example",
            null,
            1,
            "unsure",
            null,
            "asap",
            null,
            UUID.randomUUID(),
            "+919000000000",
            null),
        "Home · 12 Road, Bengaluru",
        NOW);
  }

  private MedicineRequest request(UUID id) {
    MedicineRequest row = openRequest();
    return row.getId().equals(id) ? row : openRequest();
  }

  private void customer() {
    CurrentPrincipal.set(new Principal(accountId, AccountKind.CUSTOMER, null));
  }

  private void pharmacist() {
    CurrentPrincipal.set(
        new Principal(
            otherId,
            AccountKind.PLATFORM_STAFF,
            null,
            false,
            false,
            null,
            List.of(),
            List.of("pharmacist")));
  }

  private static DrugPublic drug(String id, String display, String name) {
    return new DrugPublic(
        id, name, display, null, null, null, null, null, null, null, null, null, null, null, null,
        null, false, null, null, null, null, false, List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(), List.of());
  }

  private static FmcgPublic fmcg(String id, String display, String name) {
    return new FmcgPublic(
        id, name, display, null, null, null, null, null, null, null, null, null, null, null, null,
        null, null, false, List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
  }
}
