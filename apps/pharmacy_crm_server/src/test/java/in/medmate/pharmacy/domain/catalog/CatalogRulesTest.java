package in.medmate.pharmacy.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.medmate.pharmacy.domain.catalog.CatalogRules.Display;
import in.medmate.pharmacy.domain.catalog.CatalogRules.Kind;
import in.medmate.pharmacy.domain.catalog.CatalogRules.Listing;
import in.medmate.pharmacy.domain.catalog.CatalogRules.Rx;
import in.medmate.pharmacy.domain.catalog.CatalogRules.Search;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CatalogRulesTest {

  @Test
  void searchBoundsAndLikeEscape() {
    Search search = CatalogRules.search("  Crocin  ", null);
    assertThat(search.text()).isEqualTo("Crocin");
    assertThat(search.limit()).isEqualTo(20);
    assertThat(search.exact()).isEqualTo("crocin");
    assertThat(search.contains()).isEqualTo("%crocin%");
    assertThat(search.prefix()).isEqualTo("crocin%");
    assertThat(CatalogRules.search("ab", "  ").limit()).isEqualTo(20);
    assertThat(CatalogRules.search("ab", "51").limit()).isEqualTo(50);
    assertThat(CatalogRules.search("ab", " 7 ").limit()).isEqualTo(7);
    assertThat(CatalogRules.search("a".repeat(80), "1").text()).hasSize(80);
    assertThat(CatalogRules.like("100%_A\\b")).isEqualTo("100\\%\\_a\\\\b");
    invalid(() -> CatalogRules.search(null, "1"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.search(" a ", "1"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.search("a".repeat(81), "1"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.search("ab", "0"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.search("ab", "00"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.search("ab", "1a"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.search("ab", "9999999999"), CatalogRules.QUERY);
    assertThat(CatalogRules.categoryQuery(null, null).from()).isEmpty();
    assertThat(CatalogRules.categoryQuery("  ", "3").limit()).isEqualTo(3);
    assertThat(CatalogRules.categoryQuery("  Pain  ", null).from()).isEqualTo("pain");
    assertThat(CatalogRules.categoryQuery("a".repeat(80), "1").from()).hasSize(80);
    invalid(() -> CatalogRules.categoryQuery("a".repeat(81), "1"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.categoryQuery("pain", "0"), CatalogRules.QUERY);
    assertThat(CatalogRules.browse("  Pain  ", null, null).category()).isEqualTo("Pain");
    assertThat(CatalogRules.browse("Pain", "2", "10").page()).isEqualTo(2);
    assertThat(CatalogRules.browse("Pain", "1", "100").size()).isEqualTo(100);
    invalid(() -> CatalogRules.browse(null, "1", "5"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.browse("a", "1", "5"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.browse("a".repeat(81), "1", "5"), CatalogRules.QUERY);
    invalid(() -> CatalogRules.browse("Pain", "0", "5"), CatalogRules.PAGE);
    invalid(() -> CatalogRules.browse("Pain", "1", "101"), CatalogRules.PAGE);
  }

  @Test
  void listingFiltersAndWhichSideIsQueried() {
    Listing defaults =
        CatalogRules.listing(null, null, null, null, null, null, null, null, null, null);
    assertThat(defaults.kind()).isEqualTo(Kind.BOTH);
    assertThat(defaults.display()).isEqualTo(Display.ANY);
    assertThat(defaults.prescription()).isEqualTo(Rx.ANY);
    assertThat(defaults.page()).isEqualTo(1);
    assertThat(defaults.size()).isEqualTo(25);
    assertThat(defaults.hasText()).isFalse();
    assertThat(defaults.exact()).isEmpty();
    assertThat(defaults.contains()).isEmpty();
    assertThat(defaults.prefix()).isEmpty();
    assertThat(defaults.displayToken()).isEqualTo("any");
    assertThat(defaults.prescriptionToken()).isEqualTo("any");
    assertThat(defaults.formLike()).isNull();
    assertThat(defaults.drugs()).isTrue();
    assertThat(defaults.fmcg()).isTrue();

    Listing text =
        CatalogRules.listing("", "  soap  ", "", "", " Tablet ", null, null, " GSK ", "2", "100");
    assertThat(text.kind()).isEqualTo(Kind.BOTH);
    assertThat(text.text()).isEqualTo("soap");
    assertThat(text.hasText()).isTrue();
    assertThat(text.exact()).isEqualTo("soap");
    assertThat(text.contains()).isEqualTo("%soap%");
    assertThat(text.prefix()).isEqualTo("soap%");
    assertThat(text.formLike()).isEqualTo("%tablet%");
    assertThat(text.marketerLike()).isEqualTo("%gsk%");
    assertThat(text.page()).isEqualTo(2);
    assertThat(text.size()).isEqualTo(100);
    assertThat(text.drugs()).isTrue();
    assertThat(text.fmcg()).isTrue();

    Listing drugOnly =
        CatalogRules.listing("drug", "a", "any", "yes", null, "tab", null, null, "1", "1");
    assertThat(drugOnly.prescription()).isEqualTo(Rx.YES);
    assertThat(drugOnly.prescriptionToken()).isEqualTo("yes");
    assertThat(drugOnly.medicineTypeLike()).isEqualTo("%tab%");
    assertThat(drugOnly.drugs()).isTrue();
    assertThat(drugOnly.fmcg()).isFalse();

    Listing fmcgOnly =
        CatalogRules.listing("fmcg", null, "missing", "any", null, null, "soap", null, null, null);
    assertThat(fmcgOnly.display()).isEqualTo(Display.MISSING);
    assertThat(fmcgOnly.displayToken()).isEqualTo("missing");
    assertThat(fmcgOnly.fmcgTypeLike()).isEqualTo("%soap%");
    assertThat(fmcgOnly.drugs()).isFalse();
    assertThat(fmcgOnly.fmcg()).isTrue();

    Listing neither =
        CatalogRules.listing("both", " ", "present", "no", null, "tab", "soap", null, null, "25");
    assertThat(neither.display()).isEqualTo(Display.PRESENT);
    assertThat(neither.text()).isNull();
    assertThat(neither.drugs()).isFalse();
    assertThat(neither.fmcg()).isFalse();

    assertThat(
            CatalogRules.listing("both", null, "any", "no", null, null, null, null, null, null)
                .fmcg())
        .isFalse();
    Listing typed =
        CatalogRules.listing("both", null, null, "any", null, "tab", null, null, null, null);
    assertThat(typed.medicineTypeLike()).isEqualTo("%tab%");
    assertThat(typed.drugs()).isTrue();
    assertThat(typed.fmcg()).isFalse();
    assertThat(
            CatalogRules.listing("drug", null, null, "any", null, null, "soap", null, null, null)
                .drugs())
        .isFalse();

    invalid(
        () -> CatalogRules.listing("DRUG", null, null, null, null, null, null, null, null, null),
        CatalogRules.FILTER);
    invalid(
        () -> CatalogRules.listing("both", null, "no", null, null, null, null, null, null, null),
        CatalogRules.FILTER);
    invalid(
        () ->
            CatalogRules.listing("both", null, null, "missing", null, null, null, null, null, null),
        CatalogRules.FILTER);
    invalid(
        () ->
            CatalogRules.listing(
                "both", "a".repeat(81), null, null, null, null, null, null, null, null),
        CatalogRules.QUERY);
    invalid(
        () ->
            CatalogRules.listing(
                "both", "ok", null, null, "a".repeat(81), null, null, null, null, null),
        CatalogRules.FILTER);
    invalid(
        () -> CatalogRules.listing("both", null, null, null, null, null, null, null, "0", "1"),
        CatalogRules.PAGE);
    invalid(
        () -> CatalogRules.listing("both", null, null, null, null, null, null, null, " ", "1"),
        CatalogRules.PAGE);
    invalid(
        () -> CatalogRules.listing("both", null, null, null, null, null, null, null, "1", "0"),
        CatalogRules.PAGE);
    invalid(
        () -> CatalogRules.listing("both", null, null, null, null, null, null, null, "1", "101"),
        CatalogRules.PAGE);
    invalid(
        () ->
            CatalogRules.listing(
                "both", null, null, null, null, null, null, null, "9999999999", "1"),
        CatalogRules.PAGE);
    assertThat(
            CatalogRules.listing("both", "a", null, null, "  ", null, null, null, null, null)
                .form())
        .isNull();
  }

  @Test
  void idsAndPathUseTheSameLengthRule() {
    assertThat(CatalogRules.ids(" DR100, DR100, ,OT1 ")).containsExactly("DR100", "OT1");
    assertThat(CatalogRules.pathId("  DR100  ")).isEqualTo("DR100");
    CatalogRules.same("DR100", "DR100");
    invalid(() -> CatalogRules.ids(null), CatalogRules.IDS);
    invalid(() -> CatalogRules.ids("  "), CatalogRules.IDS);
    invalid(() -> CatalogRules.ids(" , "), CatalogRules.IDS);
    invalid(() -> CatalogRules.ids("a".repeat(81)), CatalogRules.IDS);
    invalid(() -> CatalogRules.ids(manyIds(201)), CatalogRules.IDS);
    invalid(() -> CatalogRules.pathId(null), CatalogRules.PRODUCT);
    invalid(() -> CatalogRules.pathId("  "), CatalogRules.PRODUCT);
    invalid(() -> CatalogRules.pathId("a".repeat(81)), CatalogRules.PRODUCT);
    invalid(() -> CatalogRules.same("DR100", "OT1"), CatalogRules.PRODUCT);
    assertThat(CatalogRules.ids(manyIds(200))).hasSize(200);
  }

  @Test
  void drugAndFmcgBodies() {
    Map<String, Object> body = fullDrug();
    DrugDraft drug = CatalogRules.drug(body);
    assertThat(drug.productId()).isEqualTo("DR100");
    assertThat(drug.productName()).isEqualTo("Crocin Advance");
    assertThat(drug.displayName()).isNull();
    assertThat(drug.pack()).isEqualTo("Strip");
    assertThat(drug.mrp()).isEqualByComparingTo("25.50");
    assertThat(drug.qtyAmount()).isEqualByComparingTo("10");
    assertThat(drug.qtyUnit()).isEqualTo(QuantityUnit.COUNT);
    assertThat(drug.packagingType()).isEqualTo(PackagingType.STRIP);
    assertThat(drug.looselySellable()).isTrue();
    assertThat(drug.prescriptionRequired()).isTrue();
    assertThat(drug.categories()).containsExactly("Pain");
    assertThat(drug.ingredients()).hasSize(1);
    assertThat(drug.ingredients().get(0).getName()).isEqualTo("Paracetamol");
    assertThat(drug.ingredients().get(0).getAmount()).isEqualByComparingTo("500");
    assertThat(drug.safety().get(0).getTopic()).isEqualTo("Liver");
    assertThat(drug.facts().get(0).getLabel()).isEqualTo("Habit");
    assertThat(drug.questions().get(0).getQuestion()).isEqualTo("When?");
    assertThat(drug.interactions().get(0).getDrug()).isEqualTo("Warfarin");
    assertThat(drug.uses()).containsExactly("Pain");

    Map<String, Object> minimal = new LinkedHashMap<>();
    minimal.put("productId", " DR100 ");
    minimal.put("productName", "Crocin");
    minimal.put("prescriptionRequired", false);
    minimal.put("mrp", 25);
    DrugDraft small = CatalogRules.drug(minimal);
    assertThat(small.productId()).isEqualTo("DR100");
    assertThat(small.mrp()).isEqualByComparingTo("25.00");
    assertThat(small.categories()).isEmpty();
    assertThat(small.ingredients()).isEmpty();

    FmcgDraft fmcg = CatalogRules.fmcg(fullFmcg());
    assertThat(fmcg.productName()).isEqualTo("Daily Wash");
    assertThat(fmcg.type()).isEqualTo("Soap");
    assertThat(fmcg.categories()).containsExactly("Skin");
    assertThat(fmcg.mrp()).isEqualByComparingTo(new BigDecimal("10.00"));
    assertThat(fmcg.packagingType()).isEqualTo(PackagingType.BOTTLE);
    assertThat(fmcg.looselySellable()).isFalse();

    invalid(() -> CatalogRules.drug(null), CatalogRules.PRODUCT);
    invalid(() -> CatalogRules.fmcg(null), CatalogRules.PRODUCT);
    invalid(() -> CatalogRules.drug(Map.of()), CatalogRules.PRODUCT);
    invalid(() -> CatalogRules.fmcg(Map.of("productId", "OT1")), CatalogRules.PRODUCT);
    Map<String, Object> longId = new LinkedHashMap<>(minimal);
    longId.put("productId", "a".repeat(81));
    invalid(() -> CatalogRules.drug(longId), CatalogRules.PRODUCT);
    Map<String, Object> badName = new LinkedHashMap<>(minimal);
    badName.put("productName", 1);
    invalid(() -> CatalogRules.drug(badName), CatalogRules.PRODUCT);
    Map<String, Object> blankName = new LinkedHashMap<>(minimal);
    blankName.put("productName", "  ");
    invalid(() -> CatalogRules.drug(blankName), CatalogRules.PRODUCT);
    Map<String, Object> badFlag = new LinkedHashMap<>(minimal);
    badFlag.put("prescriptionRequired", "false");
    invalid(() -> CatalogRules.drug(badFlag), CatalogRules.PRODUCT);
    Map<String, Object> nullFlag = new LinkedHashMap<>(minimal);
    nullFlag.put("prescriptionRequired", null);
    invalid(() -> CatalogRules.drug(nullFlag), CatalogRules.PRODUCT);
    Map<String, Object> noFlag = new LinkedHashMap<>();
    noFlag.put("productId", "DR100");
    noFlag.put("productName", "Crocin");
    invalid(() -> CatalogRules.drug(noFlag), CatalogRules.PRODUCT);
    Map<String, Object> nullMoney = new LinkedHashMap<>(minimal);
    nullMoney.put("mrp", null);
    nullMoney.put("qtyAmount", null);
    nullMoney.put("displayName", null);
    assertThat(CatalogRules.drug(nullMoney).mrp()).isNull();
    assertThat(CatalogRules.drug(nullMoney).displayName()).isNull();
    Map<String, Object> badMoney = new LinkedHashMap<>(minimal);
    badMoney.put("mrp", "25");
    invalid(() -> CatalogRules.drug(badMoney), CatalogRules.PRODUCT);
    Map<String, Object> scale = new LinkedHashMap<>(minimal);
    scale.put("mrp", new BigDecimal("1.234"));
    invalid(() -> CatalogRules.drug(scale), CatalogRules.PRODUCT);
    Map<String, Object> huge = new LinkedHashMap<>(minimal);
    huge.put("mrp", new BigDecimal("10000000000.00"));
    invalid(() -> CatalogRules.drug(huge), CatalogRules.PRODUCT);
    Map<String, Object> badQty = new LinkedHashMap<>(minimal);
    badQty.put("qtyAmount", "10");
    invalid(() -> CatalogRules.drug(badQty), CatalogRules.PRODUCT);
    Map<String, Object> badPack = new LinkedHashMap<>(minimal);
    badPack.put("packagingType", "Crate");
    invalid(() -> CatalogRules.drug(badPack), CatalogRules.PRODUCT);
    Map<String, Object> badLoose = new LinkedHashMap<>(minimal);
    badLoose.put("looselySellable", "yes");
    invalid(() -> CatalogRules.drug(badLoose), CatalogRules.PRODUCT);
    Map<String, Object> badUnit = new LinkedHashMap<>(minimal);
    badUnit.put("qtyUnit", "stone");
    invalid(() -> CatalogRules.drug(badUnit), CatalogRules.PRODUCT);
    Map<String, Object> fmcgUnit = new LinkedHashMap<>(minimal);
    fmcgUnit.put("qtyUnit", "kg");
    invalid(() -> CatalogRules.drug(fmcgUnit), CatalogRules.PRODUCT);
    Map<String, Object> looseNull = new LinkedHashMap<>(minimal);
    looseNull.put("looselySellable", null);
    assertThat(CatalogRules.drug(looseNull).looselySellable()).isFalse();
    Map<String, Object> fmcgBad = new LinkedHashMap<>(fullFmcg());
    fmcgBad.put("qtyUnit", "stone");
    invalid(() -> CatalogRules.fmcg(fmcgBad), CatalogRules.PRODUCT);
    Map<String, Object> fmcgKg = new LinkedHashMap<>(fullFmcg());
    fmcgKg.put("qtyUnit", "kg");
    assertThat(CatalogRules.fmcg(fmcgKg).qtyUnit()).isEqualTo(QuantityUnit.KG);
    Map<String, Object> fmcgPack = new LinkedHashMap<>(fullFmcg());
    fmcgPack.put("packagingType", "Crate");
    invalid(() -> CatalogRules.fmcg(fmcgPack), CatalogRules.PRODUCT);
    Map<String, Object> fmcgLoose = new LinkedHashMap<>(fullFmcg());
    fmcgLoose.put("looselySellable", "yes");
    invalid(() -> CatalogRules.fmcg(fmcgLoose), CatalogRules.PRODUCT);
    Map<String, Object> fmcgLooseNull = new LinkedHashMap<>(fullFmcg());
    fmcgLooseNull.put("looselySellable", null);
    assertThat(CatalogRules.fmcg(fmcgLooseNull).looselySellable()).isFalse();
    Map<String, Object> badList = new LinkedHashMap<>(minimal);
    badList.put("uses", "pain");
    invalid(() -> CatalogRules.drug(badList), CatalogRules.PRODUCT);
    Map<String, Object> blankItem = new LinkedHashMap<>(minimal);
    blankItem.put("uses", List.of("  "));
    invalid(() -> CatalogRules.drug(blankItem), CatalogRules.PRODUCT);
    Map<String, Object> numberItem = new LinkedHashMap<>(minimal);
    numberItem.put("uses", List.of(1));
    invalid(() -> CatalogRules.drug(numberItem), CatalogRules.PRODUCT);
    Map<String, Object> tooMany = new LinkedHashMap<>(minimal);
    tooMany.put("uses", items(201));
    invalid(() -> CatalogRules.drug(tooMany), CatalogRules.PRODUCT);
    Map<String, Object> badChild = new LinkedHashMap<>(minimal);
    badChild.put("ingredients", List.of("salt"));
    invalid(() -> CatalogRules.drug(badChild), CatalogRules.PRODUCT);
    Map<String, Object> badKey = new LinkedHashMap<>(minimal);
    Map<Object, Object> keyed = new LinkedHashMap<>();
    keyed.put(1, "x");
    badKey.put("ingredients", List.of(keyed));
    invalid(() -> CatalogRules.drug(badKey), CatalogRules.PRODUCT);
    Map<String, Object> nameless = new LinkedHashMap<>(minimal);
    nameless.put("ingredients", List.of(Map.of("strength", "500 mg")));
    invalid(() -> CatalogRules.drug(nameless), CatalogRules.PRODUCT);
    Map<String, Object> badAmount = new LinkedHashMap<>(minimal);
    badAmount.put("ingredients", List.of(Map.of("name", "Salt", "amount", "500")));
    invalid(() -> CatalogRules.drug(badAmount), CatalogRules.PRODUCT);
    Map<String, Object> noTopic = new LinkedHashMap<>(minimal);
    noTopic.put("safety", List.of(Map.of("level", "high")));
    invalid(() -> CatalogRules.drug(noTopic), CatalogRules.PRODUCT);
    Map<String, Object> noLabel = new LinkedHashMap<>(minimal);
    noLabel.put("facts", List.of(Map.of("value", "no")));
    invalid(() -> CatalogRules.drug(noLabel), CatalogRules.PRODUCT);
    Map<String, Object> noQuestion = new LinkedHashMap<>(minimal);
    noQuestion.put("questions", List.of(Map.of("answer", "yes")));
    invalid(() -> CatalogRules.drug(noQuestion), CatalogRules.PRODUCT);
    Map<String, Object> nullLists = new LinkedHashMap<>(minimal);
    nullLists.put("categories", null);
    nullLists.put("ingredients", null);
    assertThat(CatalogRules.drug(nullLists).categories()).isEmpty();
  }

  @Test
  void editorsAreAdminOrSales() {
    UUID id = UUID.randomUUID();
    assertThat(CatalogAccess.editor(null)).isFalse();
    assertThat(CatalogAccess.editor(principal(id, AccountKind.ADMIN, true, List.of()))).isFalse();
    assertThat(CatalogAccess.editor(principal(id, AccountKind.ADMIN, false, List.of()))).isTrue();
    assertThat(
            CatalogAccess.editor(principal(id, AccountKind.PLATFORM_STAFF, true, List.of("sales"))))
        .isFalse();
    assertThat(
            CatalogAccess.editor(
                principal(id, AccountKind.PLATFORM_STAFF, false, List.of("sales"))))
        .isTrue();
    assertThat(
            CatalogAccess.editor(
                principal(id, AccountKind.PLATFORM_STAFF, false, List.of("support"))))
        .isFalse();
    assertThat(CatalogAccess.editor(principal(id, AccountKind.PLATFORM_STAFF, false, List.of())))
        .isFalse();
    assertThat(CatalogAccess.editor(principal(id, AccountKind.PHARMACY_OWNER, false, List.of())))
        .isFalse();
    assertThat(CatalogAccess.editor(principal(id, AccountKind.CUSTOMER, false, List.of())))
        .isFalse();
    assertThat(MoneyText.scale2(null)).isNull();
    assertThat(MoneyText.scale2(new BigDecimal("25"))).isEqualTo("25.00");
  }

  @Test
  void utilityConstructors() throws Exception {
    for (Class<?> type :
        List.of(CatalogRules.class, CatalogAccess.class, MoneyText.class, DrugParts.class)) {
      Constructor<?> constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      constructor.newInstance();
    }
    for (Class<?> type :
        List.of(
            Drug.class,
            Fmcg.class,
            CatalogProduct.class,
            DrugParts.Ingredient.class,
            DrugParts.Safety.class,
            DrugParts.Fact.class,
            DrugParts.Question.class,
            DrugParts.Interaction.class)) {
      Constructor<?> constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      constructor.newInstance();
    }
  }

  private static Map<String, Object> fullDrug() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("productId", "DR100");
    body.put("productName", " Crocin Advance ");
    body.put("displayName", "  ");
    body.put("marketerName", "GSK");
    body.put("marketerAddress", "Mumbai");
    body.put("medicineType", "Tablet");
    body.put("introduction", "For pain");
    body.put("benefits", "Relief");
    body.put("howToUse", "After food");
    body.put("ifMiss", "Skip");
    body.put("packagingDetail", "Strip of 10");
    body.put("package", "Strip");
    body.put("qtyAmount", 10);
    body.put("qtyUnit", "count");
    body.put("packagingType", "Strip");
    body.put("looselySellable", true);
    body.put("qtyRaw", "10");
    body.put("productForm", "Tablet");
    body.put("mrp", 25.5);
    body.put("prescriptionRequired", true);
    body.put("storage", "Cool");
    body.put("howItWorks", "Blocks pain");
    body.put("countryOfOrigin", "India");
    body.put("sourceFile", "sheet.csv");
    body.put("categories", List.of(" Pain "));
    body.put("uses", List.of("Pain"));
    body.put("sideEffects", List.of("Nausea"));
    body.put("images", List.of("https://img"));
    body.put(
        "ingredients",
        List.of(
            Map.of("name", " Paracetamol ", "strength", "500 mg", "amount", 500, "unit", "mg")));
    body.put("safety", List.of(Map.of("topic", "Liver", "level", "caution", "detail", "Limit")));
    body.put("facts", List.of(Map.of("label", "Habit", "value", "no")));
    body.put("questions", List.of(Map.of("question", "When?", "answer", "Night")));
    body.put(
        "interactions",
        List.of(
            Map.of(
                "drug",
                "Warfarin",
                "route",
                "oral",
                "severity",
                "moderate",
                "otherProduct",
                "OT1",
                "interactsWith",
                "blood",
                "detail",
                "Monitor")));
    return body;
  }

  private static Map<String, Object> fullFmcg() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("productId", "OT1");
    body.put("productName", " Daily Wash ");
    body.put("displayName", "Wash");
    body.put("marketingCompany", "Hindustan");
    body.put("type", "Soap");
    body.put("packaging", "Bottle");
    body.put("package", "Bottle");
    body.put("packagingType", "Bottle");
    body.put("looselySellable", false);
    body.put("qtyAmount", new BigDecimal("1.5"));
    body.put("qtyUnit", "count");
    body.put("qtyRaw", "1");
    body.put("productForm", "Liquid");
    body.put("mrp", new BigDecimal("10"));
    body.put("information", "Gentle");
    body.put("directionsForUse", "Rinse");
    body.put("countryOfOrigin", "India");
    body.put("marketerName", "HUL");
    body.put("marketerAddress", "Mumbai");
    body.put("sourceFile", "fmcg.csv");
    body.put("categories", List.of("Skin"));
    body.put("highlights", List.of("Mild"));
    body.put("ingredients", List.of("Water"));
    body.put("benefits", List.of("Soft"));
    body.put("safety", List.of("External"));
    body.put("images", List.of("https://img"));
    return body;
  }

  private static Principal principal(
      UUID id, AccountKind kind, boolean disabled, List<String> subtypes) {
    return new Principal(id, kind, null, disabled, false, null, List.of(), subtypes);
  }

  private static List<String> items(int count) {
    List<String> values = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      values.add("a");
    }
    return values;
  }

  private static String manyIds(int count) {
    StringBuilder raw = new StringBuilder();
    for (int i = 0; i < count; i++) {
      if (i > 0) {
        raw.append(',');
      }
      raw.append('i').append(i);
    }
    return raw.toString();
  }

  private static void invalid(Runnable call, String message) {
    assertThatThrownBy(call::run).isInstanceOf(CatalogRules.Invalid.class).hasMessage(message);
  }
}
