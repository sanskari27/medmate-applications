package in.medmate.pharmacy.domain.riders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "rider_document")
public class RiderDocument {

  @Id private UUID id;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(nullable = false)
  private String slot;

  @Column(name = "object_key", nullable = false)
  private String objectKey;

  @Column(name = "content_type", nullable = false)
  private String contentType;

  @Column(name = "file_name", nullable = false)
  private String fileName;

  protected RiderDocument() {}

  public static RiderDocument create(
      UUID accountId, String slot, String objectKey, String contentType, String fileName) {
    RiderDocument row = new RiderDocument();
    row.id = UUID.randomUUID();
    row.accountId = accountId;
    row.slot = slot;
    row.objectKey = objectKey;
    row.contentType = contentType;
    row.fileName = fileName;
    return row;
  }

  public void replace(String objectKey, String contentType, String fileName) {
    this.objectKey = objectKey;
    this.contentType = contentType;
    this.fileName = fileName;
  }

  public String getSlot() {
    return slot;
  }

  public String getObjectKey() {
    return objectKey;
  }

  public String getContentType() {
    return contentType;
  }

  public String getFileName() {
    return fileName;
  }
}
