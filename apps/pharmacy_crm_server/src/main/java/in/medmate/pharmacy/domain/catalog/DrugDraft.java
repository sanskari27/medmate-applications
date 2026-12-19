package in.medmate.pharmacy.domain.catalog;

import in.medmate.pharmacy.domain.catalog.DrugParts.Fact;
import in.medmate.pharmacy.domain.catalog.DrugParts.Ingredient;
import in.medmate.pharmacy.domain.catalog.DrugParts.Interaction;
import in.medmate.pharmacy.domain.catalog.DrugParts.Question;
import in.medmate.pharmacy.domain.catalog.DrugParts.Safety;
import java.math.BigDecimal;
import java.util.List;

public record DrugDraft(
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
    String pack,
    PackagingType packagingType,
    boolean looselySellable,
    BigDecimal qtyAmount,
    QuantityUnit qtyUnit,
    String qtyRaw,
    String productForm,
    BigDecimal mrp,
    boolean prescriptionRequired,
    String storage,
    String howItWorks,
    String countryOfOrigin,
    String sourceFile,
    List<String> categories,
    List<String> uses,
    List<String> sideEffects,
    List<String> images,
    List<Ingredient> ingredients,
    List<Safety> safety,
    List<Fact> facts,
    List<Question> questions,
    List<Interaction> interactions) {}
