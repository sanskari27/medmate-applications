package in.medmate.pharmacy.application.employees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.employees.EmployeeService.EmployeeBody;
import in.medmate.pharmacy.application.employees.EmployeeService.FilePart;
import in.medmate.pharmacy.application.employees.EmployeeService.Person;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.employees.Employee;
import in.medmate.pharmacy.domain.employees.EmployeeDocument;
import in.medmate.pharmacy.domain.employees.EmployeeRules;
import in.medmate.pharmacy.domain.identity.Account;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.domain.identity.PharmacyDocument;
import in.medmate.pharmacy.persistence.employees.EmployeeDocumentRepository;
import in.medmate.pharmacy.persistence.employees.EmployeeRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class EmployeeServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-13T08:00:00Z");
  private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
  private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};
  private static final byte[] PDF = "%PDF".getBytes(StandardCharsets.US_ASCII);
  private static final ObjectMapper JSON = new ObjectMapper();

  private final EmployeeRepository employees = mock(EmployeeRepository.class);
  private final EmployeeDocumentRepository documents = mock(EmployeeDocumentRepository.class);
  private final PharmacyRepository pharmacies = mock(PharmacyRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final PharmacyDocumentRepository logos = mock(PharmacyDocumentRepository.class);
  private final RecordingStore store = new RecordingStore();
  private final List<String> calls = store.calls;
  private final Map<String, Employee> rows = new HashMap<>();
  private final List<EmployeeDocument> storedDocs = new ArrayList<>();
  private final UploadSwap swap = new UploadSwap(store);
  private final EmployeeCommits commits =
      new EmployeeCommits(
          employees,
          documents,
          pharmacies,
          swap,
          new AppClock(Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"))));
  private final EmployeeService service =
      new EmployeeService(employees, documents, pharmacies, accounts, logos, store, swap, commits);
  private final UUID accountId = UUID.randomUUID();
  private final UUID pharmacyId = UUID.randomUUID();
  private Pharmacy pharmacy;

  @BeforeEach
  void setUp() throws Exception {
    pharmacy = new Pharmacy(pharmacyId, accountId, NOW);
    set(pharmacy, "name", "Example");
    when(employees.save(any()))
        .thenAnswer(
            invocation -> {
              calls.add("save");
              Employee row = invocation.getArgument(0);
              rows.put(row.getCode(), row);
              return row;
            });
    when(employees.findByPharmacyIdAndCode(eq(pharmacyId), any()))
        .thenAnswer(invocation -> Optional.ofNullable(rows.get(invocation.getArgument(1))));
    when(employees.findByPharmacyId(pharmacyId))
        .thenAnswer(invocation -> new ArrayList<>(rows.values()));
    when(employees.findCodes(pharmacyId)).thenAnswer(invocation -> new ArrayList<>(rows.keySet()));
    when(documents.save(any()))
        .thenAnswer(
            invocation -> {
              calls.add("save-doc");
              EmployeeDocument document = invocation.getArgument(0);
              storedDocs.add(document);
              return document;
            });
    when(documents.findByPharmacyIdAndCodeOrderByCreatedAtAscIdAsc(eq(pharmacyId), any()))
        .thenAnswer(
            invocation ->
                storedDocs.stream()
                    .filter(document -> document.getCode().equals(invocation.getArgument(1)))
                    .toList());
    when(documents.findByPharmacyIdOrderByCreatedAtAscIdAsc(pharmacyId))
        .thenAnswer(invocation -> List.copyOf(storedDocs));
    when(documents.findByIdAndPharmacyIdAndCode(any(), eq(pharmacyId), any()))
        .thenAnswer(
            invocation ->
                storedDocs.stream()
                    .filter(
                        document ->
                            document.getId().equals(invocation.getArgument(0))
                                && document.getCode().equals(invocation.getArgument(2)))
                    .findFirst());
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.of(pharmacy));
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, "9000000000", "pharmacy", "Owner", NOW)));
    when(logos.findByPharmacyIdAndSlot(pharmacyId, "logo")).thenReturn(Optional.empty());
  }

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void listHidesSecretsSortsCodesAndBuildsTheWorkplace() throws Exception {
    owner();
    createFull();
    service.create(minimal(), null, List.of(), List.of());
    var listed = service.list();
    assertThat(listed.employees()).extracting(Person::id).containsExactly("EMP-001", "EMP-002");
    assertThat(listed.workplace().name()).isEqualTo("Example");
    assertThat(listed.workplace().tagline()).isEmpty();
    assertThat(listed.workplace().phone()).isEqualTo("9000000000");
    assertThat(listed.workplace().logoUrl()).isNull();
    assertThat(listed.employees().get(0).documents()).hasSize(1);
    assertThat(listed.employees().get(0).documents().get(0).createdAt()).isEqualTo(NOW.toString());
    assertThat(listed.employees().get(1).documents()).isEmpty();
    assertThat(listed.employees().get(1).photo()).isNull();
    String listJson = JSON.writeValueAsString(listed);
    assertThat(listJson).doesNotContain("\"pan\"");
    assertThat(listJson).doesNotContain("\"aadhaar\"");
    assertThat(listJson).doesNotContain("\"accountNumber\"");
    assertThat(listJson).doesNotContain("/pharmacy/employees/");

    Person detail = service.get("EMP-001").employee();
    assertThat(detail.secrets().pan()).isEqualTo("ABCDE1234F");
    assertThat(detail.secrets().aadhaar()).isEqualTo("234567890123");
    assertThat(detail.secrets().accountNumber()).isEqualTo("001122");
    assertThat(detail.department()).isEqualTo("Night counter");
    assertThat(detail.photo().contentType()).isEqualTo("image/png");
    assertThat(JSON.writeValueAsString(detail)).contains("\"pan\":\"ABCDE1234F\"");
    Person emptySecrets =
        new Person(
            "EMP-009",
            "A",
            "Pharmacist",
            null,
            "9886012345",
            null,
            null,
            null,
            null,
            "Full-time",
            0,
            "active",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            new EmployeeService.Secrets(null, null, null),
            null,
            List.of());
    assertThat(JSON.writeValueAsString(emptySecrets)).contains("\"pan\":null");

    when(logos.findByPharmacyIdAndSlot(pharmacyId, "logo"))
        .thenReturn(
            Optional.of(
                new PharmacyDocument(
                    UUID.randomUUID(), pharmacyId, "logo", "logo-key", "image/png")));
    assertThat(service.list().workplace().logoUrl()).isEqualTo("logo-key");
    when(accounts.findById(accountId)).thenReturn(Optional.empty());
    assertThat(service.list().workplace().phone()).isEmpty();
    when(accounts.findById(accountId))
        .thenReturn(Optional.of(new Account(accountId, null, "pharmacy", "Owner", NOW)));
    assertThat(service.list().workplace().phone()).isEmpty();
    when(pharmacies.findById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(service::list, HttpStatus.NOT_FOUND, EmployeeRules.PHARMACY_MISSING);
  }

  @Test
  void createAllocatesCodesAndKeepsAPartialUpdate() {
    owner();
    EmployeeBody first = createFull();
    assertThat(first.employee().id()).isEqualTo("EMP-001");
    assertThat(first.employee().salary()).isEqualTo(1200);
    assertThat(first.employee().bloodGroup()).isEqualTo("A\u2212");
    assertThat(first.employee().dob()).isEqualTo("2020-02-29");
    assertThat(rows.get("EMP-001").getPan()).isEqualTo("ABCDE1234F");
    assertThat(calls).startsWith("put", "put", "save", "save-doc");
    assertThat(calls).noneMatch(call -> call.startsWith("delete"));

    calls.clear();
    EmployeeBody second = service.create(minimal(), null, null, null);
    assertThat(second.employee().id()).isEqualTo("EMP-002");
    assertThat(second.employee().employment()).isEqualTo("Full-time");
    assertThat(second.employee().salary()).isZero();

    calls.clear();
    EmployeeBody patched =
        service.update("EMP-001", Map.of("phone", "9886012346"), null, List.of(), List.of(), false);
    assertThat(patched.employee().phone()).isEqualTo("9886012346");
    assertThat(patched.employee().secrets().pan()).isEqualTo("ABCDE1234F");
    assertThat(rows.get("EMP-001").getDepartment()).isEqualTo("Night counter");
    assertThat(rows.get("EMP-001").getName()).isEqualTo("Anjali Menon");
    assertThat(calls).containsExactly("save");

    service.update("EMP-001", Map.of("department", "  "), null, List.of(), List.of(), false);
    assertThat(rows.get("EMP-001").getDepartment()).isNull();
    assertThat(rows.get("EMP-001").getName()).isEqualTo("Anjali Menon");
  }

  @Test
  void permissionsAreCheckedBeforeLookupAndValidation() {
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.CREATE));
    assertStatus(
        () -> service.create(Map.of("status", "inactive"), null, null, null),
        HttpStatus.FORBIDDEN,
        EmployeeRules.CANNOT_SET_INACTIVE);
    verify(pharmacies, never()).lockById(any());
    assertStatus(
        () ->
            service.create(
                Map.of("name", "Anjali", "phone", "12", "position", "Pharmacist"),
                null,
                List.of(),
                List.of()),
        HttpStatus.BAD_REQUEST,
        EmployeeRules.PHONE_INVALID);
    verify(employees, never()).save(any());

    assertStatus(
        () -> service.update("EMP-009", Map.of("phone", "12"), null, null, null, false),
        HttpStatus.FORBIDDEN,
        EmployeeRules.CANNOT_UPDATE);
    verify(employees, never()).findByPharmacyIdAndCode(any(), any());

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.UPDATE));
    assertStatus(
        () -> service.update("EMP-001", Map.of("phone", "12"), null, List.of(), List.of(), false),
        HttpStatus.BAD_REQUEST,
        EmployeeRules.PHONE_INVALID);
    verify(employees, never()).findByPharmacyIdAndCode(any(), any());
    assertStatus(
        () -> service.update("EMP-009", minimal(), null, List.of(), List.of(), false),
        HttpStatus.NOT_FOUND,
        EmployeeRules.MISSING);
    assertStatus(
        () ->
            service.update(
                "EMP-001",
                Map.of("status", "inactive", "name", "A"),
                null,
                List.of(),
                List.of(),
                false),
        HttpStatus.FORBIDDEN,
        EmployeeRules.CANNOT_SET_INACTIVE);

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.DELETE));
    assertStatus(
        () -> service.update("EMP-009", Map.of("name", "A"), null, List.of(), List.of(), false),
        HttpStatus.FORBIDDEN,
        EmployeeRules.CANNOT_UPDATE);
    owner();
    service.create(minimal(), null, List.of(), List.of());
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.UPDATE));
    assertStatus(
        () -> service.update("EMP-001", Map.of("status", "inactive"), null, null, null, false),
        HttpStatus.FORBIDDEN,
        EmployeeRules.CANNOT_SET_INACTIVE);
    assertThat(rows.get("EMP-001").getStatus()).isEqualTo("active");

    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.DELETE));
    EmployeeBody inactive =
        service.update("EMP-001", Map.of("status", "inactive"), null, null, null, false);
    assertThat(inactive.employee().status()).isEqualTo("inactive");
    assertThat(inactive.employee().secrets()).isNull();
    assertStatus(
        () ->
            service.update(
                "EMP-001", Map.of("status", "inactive"), null, List.of(), List.of(), false),
        HttpStatus.FORBIDDEN,
        EmployeeRules.CANNOT_UPDATE);
    assertThat(rows.get("EMP-001").getStatus()).isEqualTo("inactive");

    signIn(
        AccountKind.PHARMACY_STAFF,
        "approved",
        List.of(EmployeeRules.UPDATE, EmployeeRules.DELETE));
    assertThat(
            service
                .update("EMP-001", Map.of("status", "inactive"), null, List.of(), List.of(), false)
                .employee()
                .status())
        .isEqualTo("inactive");
  }

  @Test
  void filesAreWrittenBeforeTheRowAndThePreviousObjectIsDeletedAfter() throws Exception {
    owner();
    service.create(minimal(), new FilePart("face.png", PNG), List.of(), List.of());
    String oldKey = rows.get("EMP-001").getPhotoKey();
    assertThat(store.get(oldKey)).isPresent();
    calls.clear();
    service.update("EMP-001", Map.of(), new FilePart("next.jpg", JPEG), List.of(), List.of(), true);
    assertThat(calls).containsSequence("put", "save");
    assertThat(calls.get(calls.size() - 1)).isEqualTo("delete:" + oldKey);
    assertThat(store.get(oldKey)).isEmpty();
    assertThat(rows.get("EMP-001").getPhotoFileName()).isEqualTo("next.jpg");
    assertThat(rows.get("EMP-001").getPhotoContentType()).isEqualTo("image/jpeg");

    store.forced = rows.get("EMP-001").getPhotoKey();
    calls.clear();
    service.update("EMP-001", Map.of(), new FilePart("same.png", PNG), null, null, false);
    assertThat(calls).containsExactly("put", "save");
    assertThat(store.get(store.forced)).isPresent();

    store.forced = null;
    calls.clear();
    service.update("EMP-001", Map.of(), null, List.of(), List.of(), true);
    String removed = calls.get(calls.size() - 1);
    assertThat(removed).startsWith("delete:");
    assertThat(rows.get("EMP-001").getPhotoKey()).isNull();

    calls.clear();
    service.update("EMP-001", Map.of(), null, List.of(), List.of(), true);
    assertThat(calls).containsExactly("save");
    calls.clear();
    service.update("EMP-001", Map.of(), null, List.of(), List.of(), false);
    assertThat(calls).isEmpty();

    service.update(
        "EMP-001",
        Map.of(),
        null,
        List.of(new FilePart("id.pdf", PDF)),
        List.of("PAN card"),
        false);
    assertThat(storedDocs).hasSize(1);
    assertStatus(
        () ->
            service.update(
                "EMP-001",
                minimal(),
                new FilePart("bad.txt", "hello".getBytes(StandardCharsets.UTF_8)),
                List.of(),
                List.of(),
                false),
        HttpStatus.BAD_REQUEST,
        EmployeeRules.FILE_TYPE);
    assertStatus(
        () ->
            service.update(
                "EMP-001", minimal(), null, List.of(new FilePart("id.pdf", PDF)), List.of(), false),
        HttpStatus.BAD_REQUEST,
        EmployeeRules.EACH_TYPE);
    when(pharmacies.lockById(pharmacyId)).thenReturn(Optional.empty());
    assertStatus(
        () -> service.create(minimal(), null, List.of(), List.of()),
        HttpStatus.NOT_FOUND,
        EmployeeRules.PHARMACY_MISSING);
  }

  @Test
  void downloadsMissingObjectsAsNotFound() throws Exception {
    owner();
    service.create(
        minimal(),
        new FilePart("face.png", PNG),
        List.of(new FilePart(null, PDF)),
        List.of("Other"));
    assertThat(service.photo("EMP-001").contentType()).isEqualTo("image/png");
    assertThat(service.photo("EMP-001").body()).containsExactly(PNG);
    EmployeeDocument document = storedDocs.get(0);
    assertThat(service.document("EMP-001", document.getId()).contentType())
        .isEqualTo("application/pdf");
    store.delete(rows.get("EMP-001").getPhotoKey());
    assertStatus(
        () -> service.photo("EMP-001"), HttpStatus.NOT_FOUND, EmployeeRules.DOCUMENT_MISSING);
    store.delete(document.getObjectKey());
    assertStatus(
        () -> service.document("EMP-001", document.getId()),
        HttpStatus.NOT_FOUND,
        EmployeeRules.DOCUMENT_MISSING);
    set(rows.get("EMP-001"), "photoContentType", null);
    assertStatus(
        () -> service.photo("EMP-001"), HttpStatus.NOT_FOUND, EmployeeRules.DOCUMENT_MISSING);
    set(document, "contentType", null);
    assertStatus(
        () -> service.document("EMP-001", document.getId()),
        HttpStatus.NOT_FOUND,
        EmployeeRules.DOCUMENT_MISSING);
    assertStatus(() -> service.photo("EMP-009"), HttpStatus.NOT_FOUND, EmployeeRules.MISSING);
    assertStatus(
        () -> service.document("EMP-009", UUID.randomUUID()),
        HttpStatus.NOT_FOUND,
        EmployeeRules.MISSING);
    verify(documents, never()).findByIdAndPharmacyIdAndCode(any(), any(), eq("EMP-009"));
    service.create(minimal(), null, List.of(), List.of());
    assertStatus(
        () -> service.photo("EMP-002"), HttpStatus.NOT_FOUND, EmployeeRules.DOCUMENT_MISSING);
    assertStatus(
        () -> service.document("EMP-001", UUID.randomUUID()),
        HttpStatus.NOT_FOUND,
        EmployeeRules.DOCUMENT_MISSING);
    assertStatus(() -> service.get("EMP-009"), HttpStatus.NOT_FOUND, EmployeeRules.MISSING);
  }

  @Test
  void readersWritersAndUnsignedCallersAreSeparated() throws Exception {
    assertStatus(service::list, HttpStatus.UNAUTHORIZED, "Sign in to continue.");
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of());
    assertStatus(service::list, HttpStatus.FORBIDDEN, EmployeeRules.CANNOT_READ);
    assertStatus(() -> service.get("EMP-001"), HttpStatus.FORBIDDEN, EmployeeRules.CANNOT_READ);
    assertStatus(
        () -> service.create(minimal(), null, List.of(), List.of()),
        HttpStatus.FORBIDDEN,
        EmployeeRules.CANNOT_CREATE);
    signIn(AccountKind.PHARMACY_STAFF, "pending_admin", List.of(EmployeeRules.READ));
    assertStatus(service::list, HttpStatus.FORBIDDEN, EmployeeRules.CANNOT_READ);
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.READ), true);
    assertStatus(service::list, HttpStatus.FORBIDDEN, EmployeeRules.CANNOT_READ);
    CurrentPrincipal.set(new Principal(accountId, AccountKind.ADMIN, null));
    assertStatus(service::list, HttpStatus.FORBIDDEN, EmployeeRules.CANNOT_READ);
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.READ));
    assertStatus(() -> service.rejectShape(), HttpStatus.FORBIDDEN, EmployeeRules.CANNOT_UPDATE);
    owner();
    ApiException shape = service.rejectShape();
    assertThat(shape.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(shape.getMessage()).isEqualTo(EmployeeRules.NOT_OBJECT);
    assertStatus(
        () -> service.create(null, null, null, null),
        HttpStatus.BAD_REQUEST,
        EmployeeRules.NAME_REQUIRED);
    createFull();
    service.update("EMP-001", null, null, null, null, false);
    service.update(
        "EMP-001",
        Map.of("name", "Anjali Menon", "status", "inactive"),
        null,
        List.of(),
        List.of(),
        false);
    service.update(
        "EMP-001",
        Map.of("status", "inactive"),
        new FilePart("face.png", PNG),
        List.of(),
        List.of(),
        false);
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.READ));
    assertThat(service.list().employees().get(0).secrets()).isNull();
    assertThat(service.get("EMP-001").employee().secrets()).isNull();
    assertThat(service.export(null, null, null)).contains("EMP-001").doesNotContain("ABCDE1234F");
    signIn(
        AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.READ, EmployeeRules.UPDATE));
    assertThat(service.get("EMP-001").employee().secrets().pan()).isEqualTo("ABCDE1234F");
    assertThat(service.export(null, null, null)).contains("ABCDE1234F");
    signIn(AccountKind.PHARMACY_STAFF, "approved", List.of(EmployeeRules.UPDATE));
    assertThat(
            service
                .update("EMP-001", Map.of("note", "desk"), null, List.of(), List.of(), false)
                .employee()
                .secrets()
                .pan())
        .isEqualTo("ABCDE1234F");
    assertThat(rows.get("EMP-001").getPan()).isEqualTo("ABCDE1234F");
    signIn(
        AccountKind.PHARMACY_STAFF,
        "approved",
        List.of(EmployeeRules.CREATE, EmployeeRules.DELETE));
    assertThat(
            service
                .create(
                    Map.of(
                        "name",
                        "Inactive",
                        "phone",
                        "9886012347",
                        "position",
                        "Cashier",
                        "status",
                        "inactive"),
                    null,
                    List.of(),
                    List.of())
                .employee()
                .status())
        .isEqualTo("inactive");
  }

  private EmployeeBody createFull() {
    Map<String, Object> body = new HashMap<>();
    body.put("name", "Anjali Menon");
    body.put("phone", "9886012345");
    body.put("position", "Pharmacist");
    body.put("department", "Night counter");
    body.put("email", "a@b.c");
    body.put("address", "Road");
    body.put("dob", "2020-02-29");
    body.put("joinedOn", "2024-01-02");
    body.put("employment", "Part-time");
    body.put("salary", 1200);
    body.put("status", "active");
    body.put("pan", "ABCDE1234F");
    body.put("aadhaar", "234567890123");
    body.put("bankName", "HDFC");
    body.put("accountName", "Anjali");
    body.put("accountNumber", "001122");
    body.put("ifsc", "HDFC0001234");
    body.put("upi", "anjali@upi");
    body.put("emergencyName", "Raj");
    body.put("emergencyPhone", "9886012346");
    body.put("note", "note");
    body.put("bloodGroup", "A\u2212");
    return service.create(
        body,
        new FilePart("face.png", PNG),
        List.of(new FilePart("id.pdf", PDF)),
        List.of("Aadhaar card"));
  }

  private static Map<String, Object> minimal() {
    return Map.of("name", "Anjali Menon", "phone", "9886012345", "position", "Pharmacist");
  }

  private void owner() {
    signIn(AccountKind.PHARMACY_OWNER, "approved", List.of());
  }

  private void signIn(AccountKind kind, String status, List<String> permissions) {
    signIn(kind, status, permissions, false);
  }

  private void signIn(AccountKind kind, String status, List<String> permissions, boolean disabled) {
    CurrentPrincipal.set(
        new Principal(
            accountId, kind, pharmacyId, disabled, false, status, permissions, List.of()));
  }

  private static void set(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static void assertStatus(Runnable call, HttpStatus status, String message) {
    assertThatThrownBy(call::run)
        .isInstanceOf(ApiException.class)
        .hasMessage(message)
        .extracting(error -> ((ApiException) error).getStatus())
        .isEqualTo(status);
  }

  private static final class RecordingStore implements DocumentStore {

    private final Map<String, byte[]> objects = new HashMap<>();
    private final List<String> calls = new ArrayList<>();
    private int sequence;
    private String forced;

    @Override
    public String put(UUID pharmacyId, String slot, byte[] body, String contentType) {
      calls.add("put");
      String key = forced != null ? forced : "key-" + sequence++;
      objects.put(key, body.clone());
      return key;
    }

    @Override
    public void delete(String objectKey) {
      calls.add("delete:" + objectKey);
      objects.remove(objectKey);
    }

    @Override
    public Optional<byte[]> get(String objectKey) {
      byte[] body = objects.get(objectKey);
      if (body == null) {
        return Optional.empty();
      }
      return Optional.of(body.clone());
    }

    @Override
    public String url(String objectKey) {
      calls.add("url");
      return objectKey;
    }
  }
}
