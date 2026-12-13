package in.medmate.pharmacy.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "pharmacy_document")
public class PharmacyDocument {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, length = 40)
  private String slot;

  @Column(name = "object_key", nullable = false, length = 240)
  private String objectKey;

  @Column(name = "content_type", nullable = false, length = 120)
  private String contentType;

  protected PharmacyDocument() {}

  public PharmacyDocument(
      UUID id, UUID pharmacyId, String slot, String objectKey, String contentType) {
    this.id = id;
    this.pharmacyId = pharmacyId;
    this.slot = slot;
    this.objectKey = objectKey;
    this.contentType = contentType;
  }

  public UUID getId() {
    return id;
  }

  public UUID getPharmacyId() {
    return pharmacyId;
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

  public void replace(String objectKey, String contentType) {
    this.objectKey = objectKey;
    this.contentType = contentType;
  }
}
