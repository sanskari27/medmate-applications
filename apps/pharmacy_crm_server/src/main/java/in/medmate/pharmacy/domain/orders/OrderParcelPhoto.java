package in.medmate.pharmacy.domain.orders;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_parcel_photo")
public class OrderParcelPhoto {

  @Id
  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "content_type", nullable = false, columnDefinition = "text")
  private String contentType;

  @Column(name = "file_name", nullable = false, columnDefinition = "text")
  private String fileName;

  @Column(nullable = false)
  private byte[] body;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected OrderParcelPhoto() {}

  public static OrderParcelPhoto open(
      UUID orderId, String contentType, String fileName, byte[] body, Instant createdAt) {
    OrderParcelPhoto row = new OrderParcelPhoto();
    row.orderId = orderId;
    row.contentType = contentType;
    row.fileName = fileName;
    row.body = body;
    row.createdAt = createdAt;
    return row;
  }

  public void replace(String contentType, String fileName, byte[] body, Instant createdAt) {
    this.contentType = contentType;
    this.fileName = fileName;
    this.body = body;
    this.createdAt = createdAt;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public String getContentType() {
    return contentType;
  }

  public String getFileName() {
    return fileName;
  }

  public byte[] getBody() {
    return body;
  }
}
