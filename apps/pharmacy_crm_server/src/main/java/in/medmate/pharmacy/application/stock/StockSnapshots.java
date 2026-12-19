package in.medmate.pharmacy.application.stock;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Ingredient;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class StockSnapshots {

  private StockSnapshots() {}

  public record Snapshot(
      String productId,
      String name,
      String marketer,
      String composition,
      String form,
      String pack,
      String type,
      boolean prescriptionRequired,
      String mrp,
      String packagingType,
      BigDecimal qtyAmount,
      String qtyUnit,
      boolean looselySellable) {}

  public record Hit(String productId, String name, String marketer, String pack, String mrp) {}

  public static Snapshot drug(DrugPublic drug) {
    return new Snapshot(
        drug.productId(),
        name(drug.productName(), drug.displayName(), drug.productId()),
        blank(drug.marketerName()),
        composition(drug.ingredients()),
        blank(drug.productForm()),
        blank(drug.pack()),
        blank(drug.medicineType()),
        drug.prescriptionRequired(),
        drug.mrp(),
        blank(drug.packagingType()),
        drug.qtyAmount(),
        blank(drug.qtyUnit()),
        drug.looselySellable());
  }

  public static Snapshot fmcg(FmcgPublic row) {
    String marketer = blank(row.marketerName());
    if (marketer == null) {
      marketer = blank(row.marketingCompany());
    }
    return new Snapshot(
        row.productId(),
        name(row.productName(), row.displayName(), row.productId()),
        marketer,
        join(row.ingredients()),
        blank(row.productForm()),
        blank(row.pack()),
        blank(row.type()),
        false,
        row.mrp(),
        blank(row.packagingType()),
        row.qtyAmount(),
        blank(row.qtyUnit()),
        row.looselySellable());
  }

  public static List<Hit> search(SearchResult result) {
    List<Hit> hits = new ArrayList<>();
    if (result.drug() != null) {
      result
          .drug()
          .forEach(
              drug ->
                  hits.add(
                      new Hit(
                          drug.productId(),
                          name(drug.productName(), drug.displayName(), drug.productId()),
                          blank(drug.marketerName()),
                          blank(drug.pack()),
                          drug.mrp())));
    }
    if (result.fmcg() != null) {
      result
          .fmcg()
          .forEach(
              row -> {
                String marketer = blank(row.marketerName());
                if (marketer == null) {
                  marketer = blank(row.marketingCompany());
                }
                hits.add(
                    new Hit(
                        row.productId(),
                        name(row.productName(), row.displayName(), row.productId()),
                        marketer,
                        blank(row.pack()),
                        row.mrp()));
              });
    }
    return List.copyOf(hits);
  }

  private static String composition(List<Ingredient> rows) {
    if (rows == null || rows.isEmpty()) {
      return null;
    }
    StringBuilder text = new StringBuilder();
    for (Ingredient row : rows) {
      if (text.length() > 0) {
        text.append(", ");
      }
      String ingredient = row.name() == null ? "" : row.name().trim();
      text.append(ingredient);
      if (row.strength() != null && !row.strength().isBlank()) {
        if (!ingredient.isEmpty()) {
          text.append(' ');
        }
        text.append(row.strength().trim());
      }
    }
    String value = text.toString().trim();
    return value.isEmpty() ? null : value;
  }

  private static String join(List<String> parts) {
    if (parts == null || parts.isEmpty()) {
      return null;
    }
    StringBuilder text = new StringBuilder();
    for (String part : parts) {
      if (part == null || part.isBlank()) {
        continue;
      }
      if (text.length() > 0) {
        text.append(", ");
      }
      text.append(part.trim());
    }
    return text.length() == 0 ? null : text.toString();
  }

  private static String name(String productName, String displayName, String id) {
    if (productName != null && !productName.isBlank()) {
      return productName.trim();
    }
    if (displayName != null && !displayName.isBlank()) {
      return displayName.trim();
    }
    return id;
  }

  private static String blank(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.trim();
  }
}
