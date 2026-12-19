package in.medmate.pharmacy.feature.employees;

import com.fasterxml.jackson.databind.JsonNode;
import in.medmate.pharmacy.application.employees.EmployeeService;
import in.medmate.pharmacy.application.employees.EmployeeService.EmployeeBody;
import in.medmate.pharmacy.application.employees.EmployeeService.EmployeeList;
import in.medmate.pharmacy.application.employees.EmployeeService.StoredFile;
import in.medmate.pharmacy.shared.web.ApiResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class EmployeeController {

  private final EmployeeService employees;

  public EmployeeController(EmployeeService employees) {
    this.employees = employees;
  }

  @GetMapping("/pharmacy/employees")
  public ResponseEntity<ApiResponse<EmployeeList>> list() {
    return ResponseEntity.ok(ApiResponse.ok(employees.list()));
  }

  @GetMapping(value = "/pharmacy/employees/export", produces = "text/csv")
  public ResponseEntity<String> export(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String position,
      @RequestParam(required = false) String status) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/csv"))
        .body(employees.export(q, position, status));
  }

  @GetMapping("/pharmacy/employees/{code}")
  public ResponseEntity<ApiResponse<EmployeeBody>> one(@PathVariable String code) {
    return ResponseEntity.ok(ApiResponse.ok(employees.get(code)));
  }

  @PostMapping(value = "/pharmacy/employees", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ApiResponse<EmployeeBody>> create(
      @RequestBody(required = false) JsonNode body) {
    return created(employees.create(EmployeeForms.json(body), null, List.of(), List.of()));
  }

  @PostMapping(value = "/pharmacy/employees", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<EmployeeBody>> createUpload(
      @RequestParam(required = false) String name,
      @RequestParam(required = false) String phone,
      @RequestParam(required = false) String position,
      @RequestParam(required = false) String department,
      @RequestParam(required = false) String email,
      @RequestParam(required = false) String address,
      @RequestParam(required = false) String dob,
      @RequestParam(required = false) String joinedOn,
      @RequestParam(required = false) String employment,
      @RequestParam(required = false) String salary,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String pan,
      @RequestParam(required = false) String aadhaar,
      @RequestParam(required = false) String bankName,
      @RequestParam(required = false) String accountName,
      @RequestParam(required = false) String accountNumber,
      @RequestParam(required = false) String ifsc,
      @RequestParam(required = false) String upi,
      @RequestParam(required = false) String emergencyName,
      @RequestParam(required = false) String emergencyPhone,
      @RequestParam(required = false) String note,
      @RequestParam(required = false) String bloodGroup,
      @RequestPart(value = "photo", required = false) MultipartFile photo,
      @RequestPart(value = "documents", required = false) List<MultipartFile> documents,
      @RequestParam(value = "documentTypes", required = false) List<String> documentTypes) {
    return created(
        employees.create(
            fields(
                name,
                phone,
                position,
                department,
                email,
                address,
                dob,
                joinedOn,
                employment,
                salary,
                status,
                pan,
                aadhaar,
                bankName,
                accountName,
                accountNumber,
                ifsc,
                upi,
                emergencyName,
                emergencyPhone,
                note,
                bloodGroup),
            EmployeeForms.file(photo, "photo"),
            EmployeeForms.files(documents),
            documentTypes == null ? List.of() : documentTypes));
  }

  @PatchMapping(value = "/pharmacy/employees/{code}", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ApiResponse<EmployeeBody>> update(
      @PathVariable String code, @RequestBody(required = false) JsonNode body) {
    if (EmployeeForms.rejected(body)) {
      throw employees.rejectShape();
    }
    return ResponseEntity.ok(
        ApiResponse.ok(
            employees.update(
                code,
                EmployeeForms.json(body),
                null,
                List.of(),
                List.of(),
                EmployeeForms.removePhoto(body))));
  }

  @PatchMapping(
      value = "/pharmacy/employees/{code}",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ApiResponse<EmployeeBody>> updateUpload(
      @PathVariable String code,
      @RequestParam(required = false) String name,
      @RequestParam(required = false) String phone,
      @RequestParam(required = false) String position,
      @RequestParam(required = false) String department,
      @RequestParam(required = false) String email,
      @RequestParam(required = false) String address,
      @RequestParam(required = false) String dob,
      @RequestParam(required = false) String joinedOn,
      @RequestParam(required = false) String employment,
      @RequestParam(required = false) String salary,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String pan,
      @RequestParam(required = false) String aadhaar,
      @RequestParam(required = false) String bankName,
      @RequestParam(required = false) String accountName,
      @RequestParam(required = false) String accountNumber,
      @RequestParam(required = false) String ifsc,
      @RequestParam(required = false) String upi,
      @RequestParam(required = false) String emergencyName,
      @RequestParam(required = false) String emergencyPhone,
      @RequestParam(required = false) String note,
      @RequestParam(required = false) String bloodGroup,
      @RequestParam(required = false) String removePhoto,
      @RequestPart(value = "photo", required = false) MultipartFile photo,
      @RequestPart(value = "documents", required = false) List<MultipartFile> documents,
      @RequestParam(value = "documentTypes", required = false) List<String> documentTypes) {
    return ResponseEntity.ok(
        ApiResponse.ok(
            employees.update(
                code,
                fields(
                    name,
                    phone,
                    position,
                    department,
                    email,
                    address,
                    dob,
                    joinedOn,
                    employment,
                    salary,
                    status,
                    pan,
                    aadhaar,
                    bankName,
                    accountName,
                    accountNumber,
                    ifsc,
                    upi,
                    emergencyName,
                    emergencyPhone,
                    note,
                    bloodGroup),
                EmployeeForms.file(photo, "photo"),
                EmployeeForms.files(documents),
                documentTypes == null ? List.of() : documentTypes,
                EmployeeForms.removePhoto(removePhoto))));
  }

  @GetMapping("/pharmacy/employees/{code}/photo")
  public ResponseEntity<byte[]> photo(@PathVariable String code) {
    return bytes(employees.photo(code));
  }

  @GetMapping("/pharmacy/employees/{code}/documents/{documentId}")
  public ResponseEntity<byte[]> document(@PathVariable String code, @PathVariable UUID documentId) {
    return bytes(employees.document(code, documentId));
  }

  private static Map<String, Object> fields(
      String name,
      String phone,
      String position,
      String department,
      String email,
      String address,
      String dob,
      String joinedOn,
      String employment,
      String salary,
      String status,
      String pan,
      String aadhaar,
      String bankName,
      String accountName,
      String accountNumber,
      String ifsc,
      String upi,
      String emergencyName,
      String emergencyPhone,
      String note,
      String bloodGroup) {
    return EmployeeForms.fields(
        name,
        phone,
        position,
        department,
        email,
        address,
        dob,
        joinedOn,
        employment,
        salary,
        status,
        pan,
        aadhaar,
        bankName,
        accountName,
        accountNumber,
        ifsc,
        upi,
        emergencyName,
        emergencyPhone,
        note,
        bloodGroup);
  }

  private static ResponseEntity<ApiResponse<EmployeeBody>> created(EmployeeBody body) {
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(body));
  }

  private static ResponseEntity<byte[]> bytes(StoredFile file) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.parseMediaType(file.contentType()))
        .body(file.body());
  }
}
