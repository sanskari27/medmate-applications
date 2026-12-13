package in.medmate.pharmacy.domain.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "catalog_product")
public class CatalogProduct {

  @Id
  @Column(name = "product_id", columnDefinition = "text")
  private String productId;

  protected CatalogProduct() {}

  public CatalogProduct(String productId) {
    this.productId = productId;
  }

  public String getProductId() {
    return productId;
  }
}
