package in.medmate.pharmacy.domain.catalog;

import in.medmate.pharmacy.domain.catalog.DrugParts.Fact;
import in.medmate.pharmacy.domain.catalog.DrugParts.Ingredient;
import in.medmate.pharmacy.domain.catalog.DrugParts.Interaction;
import in.medmate.pharmacy.domain.catalog.DrugParts.Question;
import in.medmate.pharmacy.domain.catalog.DrugParts.Safety;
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
@Table(name = "drugs")
public class Drug {

  @Id
  @Column(name = "product_id", columnDefinition = "text")
  private String productId;

  @Column(name = "product_name", nullable = false, columnDefinition = "text")
  private String productName;

  @Column(name = "display_name", columnDefinition = "text")
  private String displayName;

  @Column(name = "marketer_name", columnDefinition = "text")
  private String marketerName;

  @Column(name = "marketer_address", columnDefinition = "text")
  private String marketerAddress;

  @Column(name = "medicine_type", columnDefinition = "text")
  private String medicineType;

  @Column(columnDefinition = "text")
  private String introduction;

  @Column(columnDefinition = "text")
  private String benefits;

  @Column(name = "how_to_use", columnDefinition = "text")
  private String howToUse;

  @Column(name = "if_miss", columnDefinition = "text")
  private String ifMiss;

  @Column(name = "packaging_detail", columnDefinition = "text")
  private String packagingDetail;

  @Column(name = "package", columnDefinition = "text")
  private String pack;

  @Convert(converter = PackagingTypeConverter.class)
  @Column(name = "packaging_type", columnDefinition = "text")
  private PackagingType packagingType;

  @Column(name = "loosely_sellable", nullable = false)
  private boolean looselySellable;

  @Column(name = "qty_amount")
  private BigDecimal qtyAmount;

  @Convert(converter = DrugQuantityUnitConverter.class)
  @Column(name = "qty_unit", columnDefinition = "text")
  private QuantityUnit qtyUnit;

  @Column(name = "qty_raw", columnDefinition = "text")
  private String qtyRaw;

  @Column(name = "product_form", columnDefinition = "text")
  private String productForm;

  @Column(precision = 12, scale = 2)
  private BigDecimal mrp;

  @Column(name = "prescription_required", nullable = false)
  private boolean prescriptionRequired;

  @Column(columnDefinition = "text")
  private String storage;

  @Column(name = "how_it_works", columnDefinition = "text")
  private String howItWorks;

  @Column(name = "country_of_origin", columnDefinition = "text")
  private String countryOfOrigin;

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
  @CollectionTable(name = "drug_categories", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "segment", nullable = false, columnDefinition = "text")
  private List<String> categories = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "drug_uses", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "use_text", nullable = false, columnDefinition = "text")
  private List<String> uses = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "drug_side_effects", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "effect", nullable = false, columnDefinition = "text")
  private List<String> sideEffects = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "drug_images", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  @Column(name = "url", nullable = false, columnDefinition = "text")
  private List<String> images = new ArrayList<>();

  @Formula(
      "(exists (select 1 from drug_images img where img.product_id = product_id and btrim(img.url) <> ''))")
  private boolean pictured;

  @ElementCollection
  @CollectionTable(name = "drug_ingredients", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  private List<Ingredient> ingredients = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "drug_safety", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  private List<Safety> safety = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "drug_facts", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  private List<Fact> facts = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "drug_questions", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  private List<Question> questions = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "drug_interactions", joinColumns = @JoinColumn(name = "product_id"))
  @OrderColumn(name = "position")
  private List<Interaction> interactions = new ArrayList<>();

  protected Drug() {}

  public static Drug create(DrugDraft draft, UUID actor, Instant when) {
    Drug drug = new Drug();
    drug.productId = draft.productId();
    drug.createdBy = actor;
    drug.createdAt = when;
    drug.apply(draft, actor, when);
    return drug;
  }

  public void replace(DrugDraft draft, UUID actor, Instant when) {
    apply(draft, actor, when);
  }

  private void apply(DrugDraft draft, UUID actor, Instant when) {
    this.productName = draft.productName();
    this.displayName = draft.displayName();
    this.marketerName = draft.marketerName();
    this.marketerAddress = draft.marketerAddress();
    this.medicineType = draft.medicineType();
    this.introduction = draft.introduction();
    this.benefits = draft.benefits();
    this.howToUse = draft.howToUse();
    this.ifMiss = draft.ifMiss();
    this.packagingDetail = draft.packagingDetail();
    this.pack = draft.pack();
    this.packagingType = draft.packagingType();
    this.looselySellable = draft.looselySellable();
    this.qtyAmount = draft.qtyAmount();
    this.qtyUnit = draft.qtyUnit();
    this.qtyRaw = draft.qtyRaw();
    this.productForm = draft.productForm();
    this.mrp = draft.mrp();
    this.prescriptionRequired = draft.prescriptionRequired();
    this.storage = draft.storage();
    this.howItWorks = draft.howItWorks();
    this.countryOfOrigin = draft.countryOfOrigin();
    this.sourceFile = draft.sourceFile();
    this.updatedBy = actor;
    this.updatedAt = when;
    fill(this.categories, draft.categories());
    fill(this.uses, draft.uses());
    fill(this.sideEffects, draft.sideEffects());
    fill(this.images, draft.images());
    this.ingredients.clear();
    this.ingredients.addAll(draft.ingredients());
    this.safety.clear();
    this.safety.addAll(draft.safety());
    this.facts.clear();
    this.facts.addAll(draft.facts());
    this.questions.clear();
    this.questions.addAll(draft.questions());
    this.interactions.clear();
    this.interactions.addAll(draft.interactions());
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

  public String getMarketerName() {
    return marketerName;
  }

  public String getMarketerAddress() {
    return marketerAddress;
  }

  public String getMedicineType() {
    return medicineType;
  }

  public String getIntroduction() {
    return introduction;
  }

  public String getBenefits() {
    return benefits;
  }

  public String getHowToUse() {
    return howToUse;
  }

  public String getIfMiss() {
    return ifMiss;
  }

  public String getPackagingDetail() {
    return packagingDetail;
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

  public boolean isPrescriptionRequired() {
    return prescriptionRequired;
  }

  public String getStorage() {
    return storage;
  }

  public String getHowItWorks() {
    return howItWorks;
  }

  public String getCountryOfOrigin() {
    return countryOfOrigin;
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

  public List<String> getUses() {
    return uses;
  }

  public List<String> getSideEffects() {
    return sideEffects;
  }

  public List<String> getImages() {
    return images;
  }

  public List<Ingredient> getIngredients() {
    return ingredients;
  }

  public List<Safety> getSafety() {
    return safety;
  }

  public List<Fact> getFacts() {
    return facts;
  }

  public List<Question> getQuestions() {
    return questions;
  }

  public List<Interaction> getInteractions() {
    return interactions;
  }
}
