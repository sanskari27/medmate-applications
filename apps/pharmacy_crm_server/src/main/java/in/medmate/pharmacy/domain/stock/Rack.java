package in.medmate.pharmacy.domain.stock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "rack")
public class Rack {

  @Id private UUID id;

  @Column(name = "pharmacy_id", nullable = false)
  private UUID pharmacyId;

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  protected Rack() {}

  public static Rack create(UUID pharmacyId, String code) {
    Rack row = new Rack();
    row.id = UUID.randomUUID();
    row.pharmacyId = pharmacyId;
    row.code = code;
    return row;
  }

  public String getCode() {
    return code;
  }
}
