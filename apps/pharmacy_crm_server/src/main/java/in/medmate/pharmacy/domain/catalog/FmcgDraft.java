package in.medmate.pharmacy.domain.catalog;

import java.math.BigDecimal;
import java.util.List;

public record FmcgDraft(
    String productId,
    String productName,
    String displayName,
    String marketingCompany,
    String type,
    String packaging,
    String pack,
    PackagingType packagingType,
    boolean looselySellable,
    BigDecimal qtyAmount,
    QuantityUnit qtyUnit,
    String qtyRaw,
    String productForm,
    BigDecimal mrp,
    String information,
    String directionsForUse,
    String countryOfOrigin,
    String marketerName,
    String marketerAddress,
    String sourceFile,
    List<String> categories,
    List<String> highlights,
    List<String> ingredients,
    List<String> benefits,
    List<String> safety,
    List<String> images) {}
