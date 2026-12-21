package in.medmate.pharmacy.application.stock;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugSummary;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgSummary;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.Ingredient;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.SearchResult;
import in.medmate.pharmacy.application.stock.StockSnapshots.Hit;
import in.medmate.pharmacy.application.stock.StockSnapshots.Snapshot;
import java.lang.reflect.Constructor;
import java.util.List;
import org.junit.jupiter.api.Test;

class StockSnapshotsTest {

  @Test
  void drugAndFmcgSnapshotsKeepTheShelfFields() throws Exception {
    Snapshot named =
        StockSnapshots.drug(
            drug("DR1", " Para ", "Display", " GSK ", "Tablet", "Strip", "500 mg", true, "25.00"));
    assertThat(named.name()).isEqualTo("Para");
    assertThat(named.marketer()).isEqualTo("GSK");
    assertThat(named.composition()).isEqualTo("Paracetamol 500 mg");
    assertThat(named.form()).isEqualTo("Tablet");
    assertThat(named.pack()).isEqualTo("Strip");
    assertThat(named.prescriptionRequired()).isTrue();
    assertThat(named.mrp()).isEqualTo("25.00");

    Snapshot display =
        StockSnapshots.drug(drug("DR2", "  ", " Shown ", null, null, "  ", null, false, null));
    assertThat(display.name()).isEqualTo("Shown");
    assertThat(display.marketer()).isNull();
    assertThat(display.composition()).isEqualTo("Paracetamol");
    assertThat(display.pack()).isNull();

    DrugPublic blank = drug("DR3", null, "  ", " ", null, null, "  ", false, null);
    assertThat(StockSnapshots.drug(blank).name()).isEqualTo("DR3");
    assertThat(
            StockSnapshots.drug(drug("DR5", null, null, null, null, null, null, false, null))
                .name())
        .isEqualTo("DR5");
    DrugPublic emptyIngredients = drug("DR4", "Name", null, null, null, null, null, false, null);
    assertThat(StockSnapshots.drug(replaceIngredients(emptyIngredients, null)).composition())
        .isNull();
    assertThat(StockSnapshots.drug(replaceIngredients(emptyIngredients, List.of())).composition())
        .isNull();
    assertThat(
            StockSnapshots.drug(
                    replaceIngredients(
                        emptyIngredients, List.of(new Ingredient(null, null, null, null))))
                .composition())
        .isNull();
    assertThat(
            StockSnapshots.drug(
                    replaceIngredients(
                        emptyIngredients,
                        List.of(
                            new Ingredient(null, null, null, null),
                            new Ingredient("A", "10 mg", null, null),
                            new Ingredient("", "20 mg", null, null))))
                .composition())
        .isEqualTo("A 10 mg, 20 mg");

    Snapshot soap =
        StockSnapshots.fmcg(
            fmcg(
                "FM1",
                null,
                " Bar ",
                null,
                "Acme",
                "Soap",
                "Bottle",
                List.of(" Glycerin ", "Aloe", "")));
    assertThat(soap.name()).isEqualTo("Bar");
    assertThat(soap.marketer()).isEqualTo("Acme");
    assertThat(soap.composition()).isEqualTo("Glycerin, Aloe");
    assertThat(soap.prescriptionRequired()).isFalse();
    assertThat(soap.type()).isEqualTo("Soap");
    FmcgPublic namedMarketer = fmcg("FM2", "Soap", null, " Hind ", null, null, null, null);
    assertThat(StockSnapshots.fmcg(namedMarketer).marketer()).isEqualTo("Hind");
    assertThat(StockSnapshots.fmcg(namedMarketer).name()).isEqualTo("Soap");
    assertThat(
            StockSnapshots.fmcg(
                    fmcg("FM3", " ", " ", " ", " ", null, " ", java.util.Arrays.asList(" ", null)))
                .name())
        .isEqualTo("FM3");
    assertThat(
            StockSnapshots.fmcg(
                    fmcg("FM3", " ", " ", " ", " ", null, " ", java.util.Arrays.asList(" ", null)))
                .composition())
        .isNull();
    assertThat(
            StockSnapshots.fmcg(fmcg("FM4", "Soap", null, null, null, null, null, List.of()))
                .composition())
        .isNull();

    List<Hit> hits =
        StockSnapshots.search(
            new SearchResult(
                List.of(
                    summary("DR1", "Para", null, "GSK", "Strip", "25.00"),
                    new DrugSummary(
                        "DR0", " ", "Shown", null, null, null, null, false, null, null, null,
                        null)),
                List.of(
                    fmcgSummary("FM1", null, "Bar", null, "Acme", "Bottle", null),
                    fmcgSummary("FM2", "Soap", null, "Hind", null, null, "10.00"))));
    assertThat(hits).hasSize(4);
    assertThat(hits.get(0).name()).isEqualTo("Para");
    assertThat(hits.get(1).name()).isEqualTo("Shown");
    assertThat(hits.get(2).marketer()).isEqualTo("Acme");
    assertThat(hits.get(2).name()).isEqualTo("Bar");
    assertThat(hits.get(3).marketer()).isEqualTo("Hind");
    assertThat(StockSnapshots.search(new SearchResult(null, null))).isEmpty();
    assertThat(StockSnapshots.search(new SearchResult(List.of(), List.of()))).isEmpty();

    Constructor<StockSnapshots> constructor = StockSnapshots.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    constructor.newInstance();
  }

  private static DrugPublic replaceIngredients(DrugPublic drug, List<Ingredient> ingredients) {
    return new DrugPublic(
        drug.productId(),
        drug.productName(),
        drug.displayName(),
        drug.marketerName(),
        drug.medicineType(),
        drug.introduction(),
        drug.benefits(),
        drug.howToUse(),
        drug.ifMiss(),
        drug.packagingDetail(),
        drug.pack(),
        drug.qtyAmount(),
        drug.qtyUnit(),
        drug.qtyRaw(),
        drug.productForm(),
        drug.mrp(),
        drug.prescriptionRequired(),
        drug.storage(),
        drug.howItWorks(),
        drug.countryOfOrigin(),
        drug.packagingType(),
        drug.looselySellable(),
        drug.categories(),
        drug.uses(),
        drug.sideEffects(),
        drug.images(),
        ingredients,
        drug.safety(),
        drug.facts(),
        drug.questions(),
        drug.interactions());
  }

  private static DrugPublic drug(
      String id,
      String name,
      String display,
      String marketer,
      String form,
      String pack,
      String strength,
      boolean prescription,
      String mrp) {
    return new DrugPublic(
        id,
        name,
        display,
        marketer,
        "Medicine",
        null,
        null,
        null,
        null,
        null,
        pack,
        null,
        null,
        null,
        form,
        mrp,
        prescription,
        null,
        null,
        null,
        null,
        false,
        List.of(),
        List.of(),
        List.of(),
        List.of(),
        List.of(new Ingredient("Paracetamol", strength, null, null)),
        List.of(),
        List.of(),
        List.of(),
        List.of());
  }

  private static FmcgPublic fmcg(
      String id,
      String name,
      String display,
      String marketer,
      String company,
      String type,
      String pack,
      List<String> ingredients) {
    return new FmcgPublic(
        id,
        name,
        display,
        company,
        type,
        null,
        pack,
        null,
        null,
        null,
        "Bar",
        null,
        null,
        null,
        null,
        marketer,
        null,
        false,
        List.of(),
        List.of(),
        ingredients,
        List.of(),
        List.of(),
        List.of());
  }

  private static DrugSummary summary(
      String id, String name, String display, String marketer, String pack, String mrp) {
    return new DrugSummary(
        id, name, display, marketer, null, null, mrp, false, pack, null, null, null);
  }

  private static FmcgSummary fmcgSummary(
      String id,
      String name,
      String display,
      String marketer,
      String company,
      String pack,
      String mrp) {
    return new FmcgSummary(
        id, name, display, marketer, company, null, null, mrp, pack, null, null, null);
  }
}
