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
        drug.getQtyUnit());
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
        row.getQtyUnit());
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
        drug.getQtyUnit(),
        drug.getQtyRaw(),
        drug.getProductForm(),
        MoneyText.scale2(drug.getMrp()),
        drug.isPrescriptionRequired(),
        drug.getStorage(),
        drug.getHowItWorks(),
        drug.getCountryOfOrigin(),
        List.copyOf(drug.getCategories()),
        List.copyOf(drug.getUses()),
        List.copyOf(drug.getSideEffects()),
        List.copyOf(drug.getImages()),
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
        drug.getQtyUnit(),
        drug.getQtyRaw(),
        drug.getProductForm(),
        MoneyText.scale2(drug.getMrp()),
        drug.isPrescriptionRequired(),
        drug.getStorage(),
        drug.getHowItWorks(),
        drug.getCountryOfOrigin(),
        drug.getSourceFile(),
        List.copyOf(drug.getCategories()),
        List.copyOf(drug.getUses()),
        List.copyOf(drug.getSideEffects()),
        List.copyOf(drug.getImages()),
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
        row.getQtyUnit(),
        row.getQtyRaw(),
        row.getProductForm(),
        MoneyText.scale2(row.getMrp()),
        row.getInformation(),
        row.getDirectionsForUse(),
        row.getCountryOfOrigin(),
        row.getMarketerName(),
        List.copyOf(row.getCategories()),
        List.copyOf(row.getHighlights()),
        List.copyOf(row.getIngredients()),
        List.copyOf(row.getBenefits()),
        List.copyOf(row.getSafety()),
        List.copyOf(row.getImages()));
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
        row.getQtyUnit(),
        row.getQtyRaw(),
        row.getProductForm(),
        MoneyText.scale2(row.getMrp()),
        row.getInformation(),
        row.getDirectionsForUse(),
        row.getCountryOfOrigin(),
        row.getMarketerName(),
        row.getMarketerAddress(),
        row.getSourceFile(),
        List.copyOf(row.getCategories()),
        List.copyOf(row.getHighlights()),
        List.copyOf(row.getIngredients()),
        List.copyOf(row.getBenefits()),
        List.copyOf(row.getSafety()),
        List.copyOf(row.getImages()));
  }

  private static List<Ingredient> ingredients(Drug drug) {
    return drug.getIngredients().stream()
        .map(
            row -> new Ingredient(row.getName(), row.getStrength(), row.getAmount(), row.getUnit()))
        .toList();
  }

  private static List<Safety> safety(Drug drug) {
    return drug.getSafety().stream()
        .map(row -> new Safety(row.getTopic(), row.getLevel(), row.getDetail()))
        .toList();
  }

  private static List<Fact> facts(Drug drug) {
    return drug.getFacts().stream().map(row -> new Fact(row.getLabel(), row.getValue())).toList();
  }

  private static List<Question> questions(Drug drug) {
    return drug.getQuestions().stream()
        .map(row -> new Question(row.getQuestion(), row.getAnswer()))
        .toList();
  }

  private static List<Interaction> interactions(Drug drug) {
    return drug.getInteractions().stream()
        .map(
            row ->
                new Interaction(
                    row.getDrug(),
                    row.getRoute(),
                    row.getSeverity(),
                    row.getOtherProduct(),
                    row.getInteractsWith(),
                    row.getDetail()))
        .toList();
  }
}
