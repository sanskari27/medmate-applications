package in.medmate.pharmacy.domain.prescriptions;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "prescription_upload_page")
public class PrescriptionUploadPage {

  @Id private UUID id;

  @Column(name = "upload_id", nullable = false)
  private UUID uploadId;

  @Column(name = "page_index", nullable = false)
  private int pageIndex;

  @Column(name = "file_name", nullable = false, length = 120)
  private String fileName;

  @Column(name = "content_type", nullable = false, length = 32)
  private String contentType;

  @Column(name = "object_key", nullable = false, unique = true, columnDefinition = "text")
  private String objectKey;

  protected PrescriptionUploadPage() {}

  public static PrescriptionUploadPage of(
      UUID uploadId, int pageIndex, String fileName, String contentType, String objectKey) {
    PrescriptionUploadPage row = new PrescriptionUploadPage();
    row.id = UUID.randomUUID();
    row.uploadId = uploadId;
    row.pageIndex = pageIndex;
    row.fileName = fileName;
    row.contentType = contentType;
    row.objectKey = objectKey;
    return row;
  }

  public UUID getUploadId() {
    return uploadId;
  }

  public int getPageIndex() {
    return pageIndex;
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
}
