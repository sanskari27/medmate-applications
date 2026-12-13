package in.medmate.pharmacy.domain.employees;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "employee_document")
public class EmployeeDocument {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(nullable = false, columnDefinition = "text")
  private String label;

  @Column(name = "file_name", nullable = false, columnDefinition = "text")
  private String fileName;

  @Column(name = "content_type", nullable = false, columnDefinition = "text")
  private String contentType;

  @Column(name = "object_key", nullable = false, columnDefinition = "text")
  private String objectKey;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected EmployeeDocument() {}

  public static EmployeeDocument create(
      UUID pharmacyId,
      String code,
      String label,
      String fileName,
      String contentType,
      String objectKey,
      Instant createdAt) {
    EmployeeDocument row = new EmployeeDocument();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.code = code;
    row.label = label;
    row.fileName = fileName;
    row.contentType = contentType;
    row.objectKey = objectKey;
    row.createdAt = createdAt;
    return row;
  }

  public UUID getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public String getLabel() {
    return label;
  }

  public String getFileName() {
    return fileName;
  }

  public String getContentType() {
    return contentType;
  }

  public String getObjectKey() {
    return objectKey;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
