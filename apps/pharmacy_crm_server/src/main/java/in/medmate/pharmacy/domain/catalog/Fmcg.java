package in.medmate.pharmacy.domain.catalog;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.Formula;

@Entity
@Table(name = "otc_fmcg")
public class Fmcg {

  @Id
  @Column(name = "product_id", columnDefinition = "text")
  private String productId;

  @Column(name = "product_name", columnDefinition = "text")
  private String productName;

  @Column(name = "display_name", columnDefinition = "text")
  private String displayName;

  @Column(name = "marketing_company", columnDefinition = "text")
  private String marketingCompany;

  @Column(columnDefinition = "text")
  private String type;

  @Column(columnDefinition = "text")
  private String packaging;

  @Column(name = "package", columnDefinition = "text")
  private String pack;

  @Convert(converter = PackagingTypeConverter.class)
  @Column(name = "packaging_type", columnDefinition = "text")
  private PackagingType packagingType;

  @Column(name = "loosely_sellable", nullable = false)
  private boolean looselySellable;

  @Column(name = "qty_amount")
  private BigDecimal qtyAmount;

  @Convert(converter = FmcgQuantityUnitConverter.class)
  @Column(name = "qty_unit", columnDefinition = "text")
  private QuantityUnit qtyUnit;

  @Column(name = "qty_raw", columnDefinition = "text")
  private String qtyRaw;

  @Column(name = "product_form", columnDefinition = "text")
  private String productForm;

  @Column(precision = 12, scale = 2)
  private BigDecimal mrp;

  @Column(columnDefinition = "text")
  private String information;

  @Column(name = "directions_for_use", columnDefinition = "text")
  private String directionsForUse;

  @Column(name = "country_of_origin", columnDefinition = "text")
  private String countryOfOrigin;

  @Column(name = "marketer_name", columnDefinition = "text")
  private String marketerName;

  @Column(name = "marketer_address", columnDefinition = "text")
  private String marketerAddress;

  @Column(name = "source_file", columnDefinition = "text")
  private String sourceFile;

  @Column(name = "created_by", nullable = false)
  private UUID createdBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_by", nullable = false)
  private UUID updatedBy;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @ElementCollection
  @CollectionTable(name = "otc_fmcg_categories", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "segment", nullable = false, columnDefinition = "text")
  private List<String> categories = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "otc_fmcg_highlights", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "highlight", nullable = false, columnDefinition = "text")
  private List<String> highlights = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "otc_fmcg_ingredients", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "ingredient", nullable = false, columnDefinition = "text")
  private List<String> ingredients = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "otc_fmcg_benefits", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "benefit", nullable = false, columnDefinition = "text")
  private List<String> benefits = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "otc_fmcg_safety", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "safety_text", nullable = false, columnDefinition = "text")
  private List<String> safety = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "otc_fmcg_images", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "url", nullable = false, columnDefinition = "text")
  private List<String> images = new ArrayList<>();

  @Formula(
      "(exists (select 1 from otc_fmcg_images img where img.product_id = product_id and btrim(img.url) <> ''))")
  private boolean pictured;

  protected Fmcg() {}

  public static Fmcg create(FmcgDraft draft, UUID actor, Instant when) {
    Fmcg row = new Fmcg();
    row.productId = draft.productId();
    row.createdBy = actor;
    row.createdAt = when;
    row.apply(draft, actor, when);
    return row;
  }

  public void replace(FmcgDraft draft, UUID actor, Instant when) {
    apply(draft, actor, when);
  }

  private void apply(FmcgDraft draft, UUID actor, Instant when) {
    this.productName = draft.productName();
    this.displayName = draft.displayName();
    this.marketingCompany = draft.marketingCompany();
    this.type = draft.type();
    this.packaging = draft.packaging();
    this.pack = draft.pack();
    this.packagingType = draft.packagingType();
    this.looselySellable = draft.looselySellable();
    this.qtyAmount = draft.qtyAmount();
    this.qtyUnit = draft.qtyUnit();
    this.qtyRaw = draft.qtyRaw();
    this.productForm = draft.productForm();
    this.mrp = draft.mrp();
    this.information = draft.information();
    this.directionsForUse = draft.directionsForUse();
    this.countryOfOrigin = draft.countryOfOrigin();
    this.marketerName = draft.marketerName();
    this.marketerAddress = draft.marketerAddress();
    this.sourceFile = draft.sourceFile();
    this.updatedBy = actor;
    this.updatedAt = when;
    fill(this.categories, draft.categories());
    fill(this.highlights, draft.highlights());
    fill(this.ingredients, draft.ingredients());
    fill(this.benefits, draft.benefits());
    fill(this.safety, draft.safety());
    fill(this.images, draft.images());
  }

  private static void fill(List<String> target, List<String> values) {
    target.clear();
    target.addAll(values);
  }

  public String getProductId() {
    return productId;
  }

  public String getProductName() {
    return productName;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getMarketingCompany() {
    return marketingCompany;
  }

  public String getType() {
    return type;
  }

  public String getPackaging() {
    return packaging;
  }

  public String getPack() {
    return pack;
  }

  public PackagingType getPackagingType() {
    return packagingType;
  }

  public boolean isLooselySellable() {
    return looselySellable;
  }

  public BigDecimal getQtyAmount() {
    return qtyAmount;
  }

  public QuantityUnit getQtyUnit() {
    return qtyUnit;
  }

  public String getQtyRaw() {
    return qtyRaw;
  }

  public String getProductForm() {
    return productForm;
  }

  public BigDecimal getMrp() {
    return mrp;
  }

  public String getInformation() {
    return information;
  }

  public String getDirectionsForUse() {
    return directionsForUse;
  }

  public String getCountryOfOrigin() {
    return countryOfOrigin;
  }

  public String getMarketerName() {
    return marketerName;
  }

  public String getMarketerAddress() {
    return marketerAddress;
  }

  public String getSourceFile() {
    return sourceFile;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public UUID getUpdatedBy() {
    return updatedBy;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public List<String> getCategories() {
    return categories;
  }

  public List<String> getHighlights() {
    return highlights;
  }

  public List<String> getIngredients() {
    return ingredients;
  }

  public List<String> getBenefits() {
    return benefits;
  }

  public List<String> getSafety() {
    return safety;
  }

  public List<String> getImages() {
    return images;
  }
}
