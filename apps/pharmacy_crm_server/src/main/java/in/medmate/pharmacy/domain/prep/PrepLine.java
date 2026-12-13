package in.medmate.pharmacy.domain.prep;

import in.medmate.pharmacy.domain.prep.PrepRules.Line;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "prep_line")
@IdClass(PrepLine.Key.class)
public class PrepLine {

  public static final class Key implements Serializable {

    public UUID listId;

    public int position;

    public Key() {}

    public Key(UUID listId, int position) {
      this.listId = listId;
      this.position = position;
    }

    @Override
    public boolean equals(Object other) {
      if (this == other) {
        return true;
      }
      if (!(other instanceof Key key)) {
        return false;
      }
      return Objects.equals(listId, key.listId) && position == key.position;
    }

    @Override
    public int hashCode() {
      return Objects.hash(listId, position);
    }
  }

  @Id
  @Column(name = "list_id", nullable = false)
  private UUID listId;

  @Id
  @Column(nullable = false)
  private int position;

  @Column(name = "product_id", nullable = false, columnDefinition = "text")
  private String productId;

  @Column(name = "product_name", nullable = false, columnDefinition = "text")
  private String productName;

  @Column(name = "batch_no", nullable = false, columnDefinition = "text")
  private String batchNo;

  @Column(columnDefinition = "text")
  private String expiry;

  private Integer qty;

  @Column(name = "free_qty")
  private Integer freeQty;

  @Column(precision = 12, scale = 2)
  private BigDecimal rate;

  @Column(precision = 12, scale = 2)
  private BigDecimal mrp;

  private Short gst;

  @Column(name = "sell_loose")
  private Boolean sellLoose;

  @Column(name = "units_per_pack")
  private Integer unitsPerPack;

  protected PrepLine() {}

  public static PrepLine create(UUID listId, int position, Line line) {
    PrepLine row = new PrepLine();
    row.listId = listId;
    row.position = position;
    row.productId = line.productId();
    row.productName = line.productName();
    row.batchNo = line.batchNo();
    row.expiry = line.expiry();
    row.qty = line.qty();
    row.freeQty = line.free();
    row.rate = line.rate();
    row.mrp = line.mrp();
    row.gst = line.gst() == null ? null : line.gst().shortValue();
    row.sellLoose = line.sellLoose();
    row.unitsPerPack = line.unitsPerPack();
    return row;
  }

  public UUID getListId() {
    return listId;
  }

  public int getPosition() {
    return position;
  }

  public String getProductId() {
    return productId;
  }

  public String getProductName() {
    return productName;
  }

  public String getBatchNo() {
    return batchNo;
  }

  public String getExpiry() {
    return expiry;
  }

  public Integer getQty() {
    return qty;
  }

  public Integer getFreeQty() {
    return freeQty;
  }

  public BigDecimal getRate() {
    return rate;
  }

  public BigDecimal getMrp() {
    return mrp;
  }

  public Integer getGst() {
    if (gst == null) {
      return null;
    }
    return Integer.valueOf(gst);
  }

  public Boolean getSellLoose() {
    return sellLoose;
  }

  public Integer getUnitsPerPack() {
    return unitsPerPack;
  }
}
