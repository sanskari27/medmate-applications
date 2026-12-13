package in.medmate.pharmacy.application.employees;

import in.medmate.pharmacy.application.identity.UploadSwap;
import in.medmate.pharmacy.application.identity.UploadSwap.Plan;
import in.medmate.pharmacy.domain.employees.Employee;
import in.medmate.pharmacy.domain.employees.EmployeeDocument;
import in.medmate.pharmacy.domain.employees.EmployeeRules;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Checked;
import in.medmate.pharmacy.domain.employees.EmployeeRules.Patch;
import in.medmate.pharmacy.domain.employees.EmployeeRules.PreparedDocument;
import in.medmate.pharmacy.persistence.employees.EmployeeDocumentRepository;
import in.medmate.pharmacy.persistence.employees.EmployeeRepository;
import in.medmate.pharmacy.persistence.identity.PharmacyRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployeeCommits {

  private final EmployeeRepository employees;
  private final EmployeeDocumentRepository documents;
  private final PharmacyRepository pharmacies;
  private final UploadSwap swap;
  private final AppClock clock;

  public EmployeeCommits(
      EmployeeRepository employees,
      EmployeeDocumentRepository documents,
      PharmacyRepository pharmacies,
      UploadSwap swap,
      AppClock clock) {
    this.employees = employees;
    this.documents = documents;
    this.pharmacies = pharmacies;
    this.swap = swap;
    this.clock = clock;
  }

  public record Saved(Employee employee, List<String> stale) {}

  @Transactional
  public Saved create(UUID pharmacyId, Patch patch, Checked files) {
    if (pharmacies.lockById(pharmacyId).isEmpty()) {
      throw ApiException.notFound(EmployeeRules.PHARMACY_MISSING);
    }
    String code = EmployeeRules.nextCode(employees.findCodes(pharmacyId));
    Employee row = Employee.create(pharmacyId, code, patch);
    Held staged = stage(pharmacyId, row, files, false);
    employees.save(row);
    saveDocuments(pharmacyId, row, staged);
    return new Saved(row, staged.stale());
  }

  @Transactional
  public Saved update(
      UUID pharmacyId,
      String code,
      Patch patch,
      Checked files,
      boolean removePhoto,
      boolean pureInactive,
      boolean canUpdate) {
    Employee row =
        employees
            .findByPharmacyIdAndCode(pharmacyId, code)
            .orElseThrow(() -> ApiException.notFound(EmployeeRules.MISSING));
    if (pureInactive && "inactive".equals(row.getStatus()) && !canUpdate) {
      throw ApiException.forbidden(EmployeeRules.CANNOT_UPDATE);
    }
    row.apply(patch);
    Held staged = stage(pharmacyId, row, files, removePhoto);
    employees.save(row);
    saveDocuments(pharmacyId, row, staged);
    return new Saved(row, staged.stale());
  }

  private record Held(
      List<UploadSwap.Staged> files,
      List<PreparedDocument> documents,
      int from,
      List<String> stale) {}

  private Held stage(UUID pharmacyId, Employee row, Checked files, boolean removePhoto) {
    List<Plan> plans = new ArrayList<>();
    if (files.photo() != null) {
      plans.add(plan(row.getCode(), "photo", files.photo().contentType(), files.photo().body()));
    }
    for (PreparedDocument document : files.documents()) {
      plans.add(
          plan(row.getCode(), "document", document.file().contentType(), document.file().body()));
    }
    List<UploadSwap.Staged> staged = plans.isEmpty() ? List.of() : swap.stage(pharmacyId, plans);
    int index = 0;
    List<String> stale = new ArrayList<>();
    if (files.photo() != null) {
      UploadSwap.Staged photo = staged.get(index);
      index = index + 1;
      String previous = row.getPhotoKey();
      row.usePhoto(photo.objectKey(), photo.contentType(), files.photo().fileName());
      if (previous != null && !previous.equals(photo.objectKey())) {
        stale.add(previous);
      }
    } else if (removePhoto) {
      if (row.getPhotoKey() != null) {
        stale.add(row.getPhotoKey());
      }
      row.clearPhoto();
    }
    return new Held(staged, files.documents(), index, List.copyOf(stale));
  }

  private void saveDocuments(UUID pharmacyId, Employee row, Held held) {
    int index = held.from();
    for (PreparedDocument document : held.documents()) {
      UploadSwap.Staged file = held.files().get(index);
      index = index + 1;
      documents.save(
          EmployeeDocument.create(
              pharmacyId,
              row.getCode(),
              document.label(),
              document.file().fileName(),
              file.contentType(),
              file.objectKey(),
              clock.instant()));
    }
  }

  private static Plan plan(String code, String kind, String contentType, byte[] body) {
    return new Plan("employees/" + code + "/" + kind, contentType, body, null);
  }
}
