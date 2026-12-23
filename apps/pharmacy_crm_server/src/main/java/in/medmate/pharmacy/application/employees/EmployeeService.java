package in.medmate.pharmacy.application.employees;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import in.medmate.pharmacy.application.employees.EmployeeCommits.Saved;
import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.ports.DocumentStore;
import in.medmate.pharmacy.domain.employees.Employee;
import in.medmate.pharmacy.domain.employees.EmployeeDocument;
import in.medmate.pharmacy.domain.employees.EmployeeRules;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Checked;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Intent;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Patch;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Upload;
import in.medmate.pharmacy.domain.identity.AccessPolicy;
import in.medmate.pharmacy.domain.identity.Pharmacy;
import in.medmate.pharmacy.persistence.employees.EmployeeDocumentRepository;
import in.medmate.pharmacy.persistence.employees.EmployeeRepository;
import in.medmate.pharmacy.persistence.identity.AccountRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyDocumentRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

@Service
public class EmployeeService {

  private final EmployeeRepository employees;
  private final EmployeeDocumentRepository documents;
  private final PharmacyRepository pharmacies;
  private final AccountRepository accounts;
  private final PharmacyDocumentRepository logos;
  private final DocumentStore store;
  private final UploadSwap swap;
  private final EmployeeCommits commits;

  public EmployeeService(
      EmployeeRepository employees,
      EmployeeDocumentRepository documents,
      PharmacyRepository pharmacies,
      AccountRepository accounts,
      PharmacyDocumentRepository logos,
      DocumentStore store,
      UploadSwap swap,
      EmployeeCommits commits) {
    this.employees = employees;
    this.documents = documents;
    this.pharmacies = pharmacies;
    this.accounts = accounts;
    this.logos = logos;
    this.store = store;
    this.swap = swap;
    this.commits = commits;
  }

  public record FilePart(String fileName, byte[] body) {}

  public record Photo(String fileName, String contentType) {}

  public record DocumentView(
      UUID id, String label, String fileName, String contentType, String createdAt) {}

  public record Secrets(String pan, String aadhaar, String accountNumber) {}

  public record Person(
      String id,
      String name,
      String position,
      String department,
      String phone,
      String email,
      String address,
      String dob,
      String joinedOn,
      String employment,
      int salary,
      String status,
      String bankName,
      String accountName,
      String ifsc,
      String upi,
      String emergencyName,
      String emergencyPhone,
      String note,
      String bloodGroup,
      @JsonInclude(JsonInclude.Include.NON_NULL) @JsonUnwrapped Secrets secrets,
      Photo photo,
      List<DocumentView> documents) {}

  public record Workplace(
      String name,
      String tagline,
      String address,
      String city,
      String state,
      String phone,
      String logoUrl) {}

  public record EmployeeBody(Workplace workplace, Person employee) {}

  public record EmployeeList(Workplace workplace, List<Person> employees) {}

  public record StoredFile(byte[] body, String contentType) {}

  public EmployeeList list() {
    Principal actor = require(EmployeeRules.READ, EmployeeRules.CANNOT_READ);
    UUID pharmacyId = actor.pharmacyId();
    Workplace workplace = workplace(pharmacyId);
    List<Employee> rows = new ArrayList<>(employees.findByPharmacyId(pharmacyId));
    rows.sort(Comparator.comparingInt(row -> EmployeeRules.sequence(row.getCode())));
    Map<String, List<EmployeeDocument>> grouped = grouped(pharmacyId);
    List<Person> people = new ArrayList<>();
    for (Employee row : rows) {
      people.add(person(row, grouped.getOrDefault(row.getCode(), List.of()), false));
    }
    return new EmployeeList(workplace, people);
  }

  public String export(String q, String position, String status) {
    Principal actor = require(EmployeeRules.READ, EmployeeRules.CANNOT_READ);
    UUID pharmacyId = actor.pharmacyId();
    String needle = q == null ? "" : q.trim().toLowerCase();
    String chosenPosition = position == null || position.isBlank() ? "all" : position;
    String chosenStatus = status == null || status.isBlank() ? "all" : status;
    List<Employee> rows = new ArrayList<>(employees.findByPharmacyId(pharmacyId));
    rows.sort(Comparator.comparingInt(row -> EmployeeRules.sequence(row.getCode())));
    List<EmployeeRules.EmployeeCsvRow> csv = new ArrayList<>();
    boolean reveal = reveal(actor);
    for (Employee row : rows) {
      if (!"all".equals(chosenPosition) && !chosenPosition.equals(row.getPosition())) {
        continue;
      }
      if (!"all".equals(chosenStatus) && !chosenStatus.equals(row.getStatus())) {
        continue;
      }
      String haystack =
          (row.getCode()
                  + " "
                  + row.getName()
                  + " "
                  + row.getPosition()
                  + " "
                  + row.getPhone()
                  + " "
                  + (row.getDepartment() == null ? "" : row.getDepartment()))
              .toLowerCase();
      if (!needle.isEmpty() && !haystack.contains(needle)) {
        continue;
      }
      String emergency =
          row.getEmergencyName() == null
              ? ""
              : row.getEmergencyName()
                  + (row.getEmergencyPhone() == null ? "" : " " + row.getEmergencyPhone());
      csv.add(
          new EmployeeRules.EmployeeCsvRow(
              row.getCode(),
              row.getName(),
              row.getPosition(),
              row.getDepartment(),
              row.getEmployment(),
              row.getStatus(),
              row.getPhone(),
              row.getEmail(),
              day(row.getDob()),
              day(row.getJoinedOn()),
              row.getSalary(),
              reveal ? row.getPan() : null,
              reveal ? row.getAadhaar() : null,
              row.getBankName(),
              row.getAccountName(),
              reveal ? row.getAccountNumber() : null,
              row.getIfsc(),
              row.getUpi(),
              emergency,
              row.getAddress()));
    }
    return EmployeeRules.csv(csv);
  }

  public EmployeeBody get(String code) {
    Principal actor = require(EmployeeRules.READ, EmployeeRules.CANNOT_READ);
    return one(actor, find(actor.pharmacyId(), code));
  }

  public EmployeeBody create(
      Map<String, Object> fields, FilePart photo, List<FilePart> documents, List<String> labels) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    Principal actor = authorizeCreate(EmployeeRules.intent(body, false, false, false));
    Patch patch = check(() -> EmployeeRules.create(body));
    Checked checked =
        check(() -> EmployeeRules.files(upload(photo), uploads(documents), types(labels)));
    Saved saved = commits.create(actor.pharmacyId(), patch, checked);
    // Object storage is outside the transaction: delete the previous object only after commit.
    swap.deletePrevious(saved.stale());
    return one(actor, saved.employee());
  }

  public EmployeeBody update(
      String code,
      Map<String, Object> fields,
      FilePart photo,
      List<FilePart> documents,
      List<String> labels,
      boolean removePhoto) {
    Map<String, Object> body = fields == null ? Map.of() : fields;
    boolean clear = removePhoto && photo == null;
    Intent intent =
        EmployeeRules.intent(body, photo != null, documents != null && !documents.isEmpty(), clear);
    Principal actor = authorizeUpdate(intent);
    Patch patch = check(() -> EmployeeRules.update(body));
    Checked checked =
        check(() -> EmployeeRules.files(upload(photo), uploads(documents), types(labels)));
    if (patch.isEmpty() && checked.photo() == null && checked.documents().isEmpty() && !clear) {
      return one(actor, find(actor.pharmacyId(), code));
    }
    boolean pure = intent.inactive() && !intent.fields() && !intent.files();
    Saved saved =
        commits.update(
            actor.pharmacyId(),
            code,
            patch,
            checked,
            clear,
            pure,
            AccessPolicy.pharmacy(actor, actor.pharmacyId(), EmployeeRules.UPDATE));
    swap.deletePrevious(saved.stale());
    return one(actor, saved.employee());
  }

  public ApiException rejectShape() {
    require(EmployeeRules.UPDATE, EmployeeRules.CANNOT_UPDATE);
    return ApiException.badRequest(EmployeeRules.NOT_OBJECT);
  }

  public StoredFile photo(String code) {
    Principal actor = require(EmployeeRules.READ, EmployeeRules.CANNOT_READ);
    Employee row = find(actor.pharmacyId(), code);
    if (row.getPhotoKey() == null || row.getPhotoContentType() == null) {
      throw ApiException.notFound(EmployeeRules.DOCUMENT_MISSING);
    }
    byte[] body =
        store
            .get(row.getPhotoKey())
            .orElseThrow(() -> ApiException.notFound(EmployeeRules.DOCUMENT_MISSING));
    return new StoredFile(body, row.getPhotoContentType());
  }

  public StoredFile document(String code, UUID documentId) {
    Principal actor = require(EmployeeRules.READ, EmployeeRules.CANNOT_READ);
    find(actor.pharmacyId(), code);
    EmployeeDocument document =
        documents
            .findByIdAndPharmacyIdAndCode(documentId, actor.pharmacyId(), code)
            .orElseThrow(() -> ApiException.notFound(EmployeeRules.DOCUMENT_MISSING));
    if (document.getContentType() == null) {
      throw ApiException.notFound(EmployeeRules.DOCUMENT_MISSING);
    }
    byte[] body =
        store
            .get(document.getObjectKey())
            .orElseThrow(() -> ApiException.notFound(EmployeeRules.DOCUMENT_MISSING));
    return new StoredFile(body, document.getContentType());
  }

  private EmployeeBody one(Principal actor, Employee row) {
    return new EmployeeBody(
        workplace(actor.pharmacyId()),
        person(
            row,
            documents.findByPharmacyIdAndCodeOrderByCreatedAtAscIdAsc(
                actor.pharmacyId(), row.getCode()),
            reveal(actor)));
  }

  private Person person(Employee row, List<EmployeeDocument> docs, boolean reveal) {
    List<DocumentView> views = new ArrayList<>();
    for (EmployeeDocument document : docs) {
      views.add(
          new DocumentView(
              document.getId(),
              document.getLabel(),
              document.getFileName(),
              document.getContentType(),
              document.getCreatedAt().toString()));
    }
    Photo photo =
        row.getPhotoKey() == null
            ? null
            : new Photo(row.getPhotoFileName(), row.getPhotoContentType());
    Secrets secrets =
        reveal ? new Secrets(row.getPan(), row.getAadhaar(), row.getAccountNumber()) : null;
    return new Person(
        row.getCode(),
        row.getName(),
        row.getPosition(),
        row.getDepartment(),
        row.getPhone(),
        row.getEmail(),
        row.getAddress(),
        day(row.getDob()),
        day(row.getJoinedOn()),
        row.getEmployment(),
        row.getSalary(),
        row.getStatus(),
        row.getBankName(),
        row.getAccountName(),
        row.getIfsc(),
        row.getUpi(),
        row.getEmergencyName(),
        row.getEmergencyPhone(),
        row.getNote(),
        row.getBloodGroup(),
        secrets,
        photo,
        views);
  }

  private Map<String, List<EmployeeDocument>> grouped(UUID pharmacyId) {
    Map<String, List<EmployeeDocument>> grouped = new HashMap<>();
    for (EmployeeDocument document :
        documents.findByPharmacyIdOrderByCreatedAtAscIdAsc(pharmacyId)) {
      grouped.computeIfAbsent(document.getCode(), key -> new ArrayList<>()).add(document);
    }
    return grouped;
  }

  private Workplace workplace(UUID pharmacyId) {
    Pharmacy pharmacy =
        pharmacies
            .findById(pharmacyId)
            .orElseThrow(() -> ApiException.notFound(EmployeeRules.PHARMACY_MISSING));
    String phone = "";
    var owner = accounts.findById(pharmacy.getOwnerAccountId());
    if (owner.isPresent()) {
      phone = text(owner.get().getPhone());
    }
    String logo =
        logos
            .findByPharmacyIdAndSlot(pharmacyId, "logo")
            .map(row -> store.url(row.getObjectKey()))
            .orElse(null);
    return new Workplace(
        text(pharmacy.getName()),
        text(pharmacy.getTagline()),
        text(pharmacy.getAddress()),
        text(pharmacy.getCity()),
        text(pharmacy.getState()),
        phone,
        logo);
  }

  private Employee find(UUID pharmacyId, String code) {
    return employees
        .findByPharmacyIdAndCode(pharmacyId, code)
        .orElseThrow(() -> ApiException.notFound(EmployeeRules.MISSING));
  }

  private Principal authorizeCreate(Intent intent) {
    Principal actor = require(EmployeeRules.CREATE, EmployeeRules.CANNOT_CREATE);
    if (intent.inactive()
        && !AccessPolicy.pharmacy(actor, actor.pharmacyId(), EmployeeRules.DELETE)) {
      throw ApiException.forbidden(EmployeeRules.CANNOT_SET_INACTIVE);
    }
    return actor;
  }

  private Principal authorizeUpdate(Intent intent) {
    Principal actor = CurrentPrincipal.require();
    UUID pharmacyId = actor.pharmacyId();
    if (intent.fields() || intent.files() || !intent.inactive()) {
      if (!AccessPolicy.pharmacy(actor, pharmacyId, EmployeeRules.UPDATE)) {
        throw ApiException.forbidden(EmployeeRules.CANNOT_UPDATE);
      }
    }
    if (intent.inactive() && !AccessPolicy.pharmacy(actor, pharmacyId, EmployeeRules.DELETE)) {
      throw ApiException.forbidden(EmployeeRules.CANNOT_SET_INACTIVE);
    }
    return actor;
  }

  private Principal require(String key, String denied) {
    Principal actor = CurrentPrincipal.require();
    if (!AccessPolicy.pharmacy(actor, actor.pharmacyId(), key)) {
      throw ApiException.forbidden(denied);
    }
    return actor;
  }

  /** Reading the staff list is common. Identity and bank numbers are for those who edit them. */
  private static boolean reveal(Principal actor) {
    return AccessPolicy.pharmacy(actor, actor.pharmacyId(), EmployeeRules.UPDATE);
  }

  private static Upload upload(FilePart part) {
    if (part == null) {
      return null;
    }
    return new Upload(part.fileName(), part.body());
  }

  private static List<Upload> uploads(List<FilePart> parts) {
    if (parts == null) {
      return List.of();
    }
    List<Upload> uploads = new ArrayList<>();
    for (FilePart part : parts) {
      uploads.add(new Upload(part.fileName(), part.body()));
    }
    return uploads;
  }

  private static List<String> types(List<String> labels) {
    return labels == null ? List.of() : labels;
  }

  private static String day(LocalDate date) {
    return date == null ? null : date.toString();
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (EmployeeRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
