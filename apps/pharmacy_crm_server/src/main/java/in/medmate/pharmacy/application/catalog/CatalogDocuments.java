package in.medmate.pharmacy.application.catalog;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

public final class CatalogDocuments {

  private CatalogDocuments() {}

  public record DrugSummary(
      String productId,
      String productName,
      String displayName,
      String marketerName,
      String medicineType,
      String productForm,
      String mrp,
      boolean prescriptionRequired,
      @JsonProperty("package") String pack,
      BigDecimal qtyAmount,
      String qtyUnit,
      String image) {}

  public record FmcgSummary(
      String productId,
      String productName,
      String displayName,
      String marketerName,
      String marketingCompany,
      String type,
      String productForm,
      String mrp,
      @JsonProperty("package") String pack,
      BigDecimal qtyAmount,
      String qtyUnit,
      String image) {}

  public record SearchResult(List<DrugSummary> drug, List<FmcgSummary> fmcg) {}

  public record CategoryResult(
      List<DrugSummary> drug, List<FmcgSummary> fmcg, int page, int size, long total) {}

  public record DrugPage(
      List<DrugSummary> items, int page, int size, long total, long missingDisplayName) {}

  public record FmcgPage(
      List<FmcgSummary> items, int page, int size, long total, long missingDisplayName) {}

  public record CatalogList(DrugPage drug, FmcgPage fmcg) {}

  public record Categories(List<String> categories) {}

  public record Ingredient(String name, String strength, BigDecimal amount, String unit) {}

  public record Safety(String topic, String level, String detail) {}

  public record Fact(String label, String value) {}

  public record Question(String question, String answer) {}

  public record Interaction(
      String drug,
      String route,
      String severity,
      String otherProduct,
      String interactsWith,
      String detail) {}

  public record DrugPublic(
      String productId,
      String productName,
      String displayName,
      String marketerName,
      String medicineType,
      String introduction,
      String benefits,
      String howToUse,
      String ifMiss,
      String packagingDetail,
      @JsonProperty("package") String pack,
      BigDecimal qtyAmount,
      String qtyUnit,
      String qtyRaw,
      String productForm,
      String mrp,
      boolean prescriptionRequired,
      String storage,
      String howItWorks,
      String countryOfOrigin,
      String packagingType,
      boolean looselySellable,
      List<String> categories,
      List<String> uses,
      List<String> sideEffects,
      List<String> images,
      List<Ingredient> ingredients,
      List<Safety> safety,
      List<Fact> facts,
      List<Question> questions,
      List<Interaction> interactions) {}

  public record DrugStaff(
      String productId,
      String productName,
      String displayName,
      String marketerName,
      String marketerAddress,
      String medicineType,
      String introduction,
      String benefits,
      String howToUse,
      String ifMiss,
      String packagingDetail,
      @JsonProperty("package") String pack,
      BigDecimal qtyAmount,
      String qtyUnit,
      String qtyRaw,
      String productForm,
      String mrp,
      boolean prescriptionRequired,
      String storage,
      String howItWorks,
      String countryOfOrigin,
      String sourceFile,
      String packagingType,
      boolean looselySellable,
      List<String> categories,
      List<String> uses,
      List<String> sideEffects,
      List<String> images,
      List<Ingredient> ingredients,
      List<Safety> safety,
      List<Fact> facts,
      List<Question> questions,
      List<Interaction> interactions) {}

  public record FmcgPublic(
      String productId,
      String productName,
      String displayName,
      String marketingCompany,
      String type,
      String packaging,
      @JsonProperty("package") String pack,
      BigDecimal qtyAmount,
      String qtyUnit,
      String qtyRaw,
      String productForm,
      String mrp,
      String information,
      String directionsForUse,
      String countryOfOrigin,
      String marketerName,
      String packagingType,
      boolean looselySellable,
      List<String> categories,
      List<String> highlights,
      List<String> ingredients,
      List<String> benefits,
      List<String> safety,
      List<String> images) {}

  public record FmcgStaff(
      String productId,
      String productName,
      String displayName,
      String marketingCompany,
      String type,
      String packaging,
      @JsonProperty("package") String pack,
      BigDecimal qtyAmount,
      String qtyUnit,
      String qtyRaw,
      String productForm,
      String mrp,
      String information,
      String directionsForUse,
      String countryOfOrigin,
      String marketerName,
      String marketerAddress,
      String sourceFile,
      String packagingType,
      boolean looselySellable,
      List<String> categories,
      List<String> highlights,
      List<String> ingredients,
      List<String> benefits,
      List<String> safety,
      List<String> images) {}

  public record PublicProduct(List<DrugPublic> drug, List<FmcgPublic> fmcg) {}

  public record PublicProducts(
      List<DrugPublic> drug, List<FmcgPublic> fmcg, List<String> missing) {}

  public record StaffProducts(List<DrugStaff> drug, List<FmcgStaff> fmcg) {}
}
