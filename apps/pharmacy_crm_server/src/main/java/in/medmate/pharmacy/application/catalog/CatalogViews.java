package in.medmate.pharmacy.application.catalog;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugStaff;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugSummary;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Fact;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgStaff;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgSummary;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Ingredient;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Interaction;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Question;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Safety;
import in.medmate.pharmacy.domain.catalog.Drug;
import in.medmate.pharmacy.domain.catalog.Fmcg;
import in.medmate.pharmacy.domain.catalog.MoneyText;
import in.medmate.pharmacy.domain.catalog.PackagingType;
import in.medmate.pharmacy.domain.catalog.QuantityUnit;
import java.util.ArrayList;
import java.util.List;

public final class CatalogViews {

  private CatalogViews() {}

  public static DrugSummary drugSummary(Drug drug) {
    return new DrugSummary(
        drug.getProductId(),
        drug.getProductName(),
        drug.getDisplayName(),
        drug.getMarketerName(),
        drug.getMedicineType(),
        drug.getProductForm(),
        MoneyText.scale2(drug.getMrp()),
        drug.isPrescriptionRequired(),
        drug.getPack(),
        drug.getQtyAmount(),
        wire(drug.getQtyUnit()),
        image(drug.getImages()));
  }

  public static FmcgSummary fmcgSummary(Fmcg row) {
    return new FmcgSummary(
        row.getProductId(),
        row.getProductName(),
        row.getDisplayName(),
        row.getMarketerName(),
        row.getMarketingCompany(),
        row.getType(),
        row.getProductForm(),
        MoneyText.scale2(row.getMrp()),
        row.getPack(),
        row.getQtyAmount(),
        wire(row.getQtyUnit()),
        image(row.getImages()));
  }

  public static DrugPublic publicDrug(Drug drug) {
    return new DrugPublic(
        drug.getProductId(),
        drug.getProductName(),
        drug.getDisplayName(),
        drug.getMarketerName(),
        drug.getMedicineType(),
        drug.getIntroduction(),
        drug.getBenefits(),
        drug.getHowToUse(),
        drug.getIfMiss(),
        drug.getPackagingDetail(),
        drug.getPack(),
        drug.getQtyAmount(),
        wire(drug.getQtyUnit()),
        drug.getQtyRaw(),
        drug.getProductForm(),
        MoneyText.scale2(drug.getMrp()),
        drug.isPrescriptionRequired(),
        drug.getStorage(),
        drug.getHowItWorks(),
        drug.getCountryOfOrigin(),
        wire(drug.getPackagingType()),
        drug.isLooselySellable(),
        texts(drug.getCategories()),
        texts(drug.getUses()),
        texts(drug.getSideEffects()),
        texts(drug.getImages()),
        ingredients(drug),
        safety(drug),
        facts(drug),
        questions(drug),
        interactions(drug));
  }

  public static DrugStaff staffDrug(Drug drug) {
    return new DrugStaff(
        drug.getProductId(),
        drug.getProductName(),
        drug.getDisplayName(),
        drug.getMarketerName(),
        drug.getMarketerAddress(),
        drug.getMedicineType(),
        drug.getIntroduction(),
        drug.getBenefits(),
        drug.getHowToUse(),
        drug.getIfMiss(),
        drug.getPackagingDetail(),
        drug.getPack(),
        drug.getQtyAmount(),
        wire(drug.getQtyUnit()),
        drug.getQtyRaw(),
        drug.getProductForm(),
        MoneyText.scale2(drug.getMrp()),
        drug.isPrescriptionRequired(),
        drug.getStorage(),
        drug.getHowItWorks(),
        drug.getCountryOfOrigin(),
        drug.getSourceFile(),
        wire(drug.getPackagingType()),
        drug.isLooselySellable(),
        texts(drug.getCategories()),
        texts(drug.getUses()),
        texts(drug.getSideEffects()),
        texts(drug.getImages()),
        ingredients(drug),
        safety(drug),
        facts(drug),
        questions(drug),
        interactions(drug));
  }

  public static FmcgPublic publicFmcg(Fmcg row) {
    return new FmcgPublic(
        row.getProductId(),
        row.getProductName(),
        row.getDisplayName(),
        row.getMarketingCompany(),
        row.getType(),
        row.getPackaging(),
        row.getPack(),
        row.getQtyAmount(),
        wire(row.getQtyUnit()),
        row.getQtyRaw(),
        row.getProductForm(),
        MoneyText.scale2(row.getMrp()),
        row.getInformation(),
        row.getDirectionsForUse(),
        row.getCountryOfOrigin(),
        row.getMarketerName(),
        wire(row.getPackagingType()),
        row.isLooselySellable(),
        texts(row.getCategories()),
        texts(row.getHighlights()),
        texts(row.getIngredients()),
        texts(row.getBenefits()),
        texts(row.getSafety()),
        texts(row.getImages()));
  }

  public static FmcgStaff staffFmcg(Fmcg row) {
    return new FmcgStaff(
        row.getProductId(),
        row.getProductName(),
        row.getDisplayName(),
        row.getMarketingCompany(),
        row.getType(),
        row.getPackaging(),
        row.getPack(),
        row.getQtyAmount(),
        wire(row.getQtyUnit()),
        row.getQtyRaw(),
        row.getProductForm(),
        MoneyText.scale2(row.getMrp()),
        row.getInformation(),
        row.getDirectionsForUse(),
        row.getCountryOfOrigin(),
        row.getMarketerName(),
        row.getMarketerAddress(),
        row.getSourceFile(),
        wire(row.getPackagingType()),
        row.isLooselySellable(),
        texts(row.getCategories()),
        texts(row.getHighlights()),
        texts(row.getIngredients()),
        texts(row.getBenefits()),
        texts(row.getSafety()),
        texts(row.getImages()));
  }

  private static String wire(PackagingType value) {
    return value == null ? null : value.wire();
  }

  private static String wire(QuantityUnit value) {
    return value == null ? null : value.wire();
  }

  private static String image(List<String> images) {
    for (String value : texts(images)) {
      if (!value.isBlank()) {
        return value;
      }
    }
    return null;
  }

  // A missing @OrderColumn slot is null. List.copyOf rejects that null.
  private static List<String> texts(List<String> values) {
    if (values.isEmpty()) {
      return List.of();
    }
    ArrayList<String> copy = new ArrayList<>();
    for (String value : values) {
      if (value != null) {
        copy.add(value);
      }
    }
    return List.copyOf(copy);
  }

  private static List<Ingredient> ingredients(Drug drug) {
    ArrayList<Ingredient> copy = new ArrayList<>();
    for (var row : drug.getIngredients()) {
      if (row != null) {
        copy.add(new Ingredient(row.getName(), row.getStrength(), row.getAmount(), row.getUnit()));
      }
    }
    return List.copyOf(copy);
  }

  private static List<Safety> safety(Drug drug) {
    ArrayList<Safety> copy = new ArrayList<>();
    for (var row : drug.getSafety()) {
      if (row != null) {
        copy.add(new Safety(row.getTopic(), row.getLevel(), row.getDetail()));
      }
    }
    return List.copyOf(copy);
  }

  private static List<Fact> facts(Drug drug) {
    ArrayList<Fact> copy = new ArrayList<>();
    for (var row : drug.getFacts()) {
      if (row != null) {
        copy.add(new Fact(row.getLabel(), row.getValue()));
      }
    }
    return List.copyOf(copy);
  }

  private static List<Question> questions(Drug drug) {
    ArrayList<Question> copy = new ArrayList<>();
    for (var row : drug.getQuestions()) {
      if (row != null) {
        copy.add(new Question(row.getQuestion(), row.getAnswer()));
      }
    }
    return List.copyOf(copy);
  }

  private static List<Interaction> interactions(Drug drug) {
    ArrayList<Interaction> copy = new ArrayList<>();
    for (var row : drug.getInteractions()) {
      if (row != null) {
        copy.add(
            new Interaction(
                row.getDrug(),
                row.getRoute(),
                row.getSeverity(),
                row.getOtherProduct(),
                row.getInteractsWith(),
                row.getDetail()));
      }
    }
    return List.copyOf(copy);
  }
}
