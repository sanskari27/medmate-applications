package in.medmate.pharmacy.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CatalogEnumsTest {

  @Test
  void packagingAndUnitsParseTheStoredLabels() {
    assertThat(PackagingType.parse(null)).isNull();
    assertThat(PackagingType.parse("  ")).isNull();
    assertThat(PackagingType.parse(" Strip ")).isEqualTo(PackagingType.STRIP);
    assertThat(PackagingType.parse("Crate")).isNull();
    assertThat(PackagingType.STRIP.wire()).isEqualTo("Strip");
    assertThat(PackagingType.parse("Canister")).isEqualTo(PackagingType.CANISTER);

    assertThat(QuantityUnit.parse(null)).isNull();
    assertThat(QuantityUnit.parse("")).isNull();
    assertThat(QuantityUnit.parse("tablet")).isEqualTo(QuantityUnit.COUNT);
    assertThat(QuantityUnit.parse("tablets")).isEqualTo(QuantityUnit.COUNT);
    assertThat(QuantityUnit.parse("er")).isEqualTo(QuantityUnit.COUNT);
    assertThat(QuantityUnit.parse("pairs")).isEqualTo(QuantityUnit.PAIR);
    assertThat(QuantityUnit.parse("pair")).isEqualTo(QuantityUnit.PAIR);
    assertThat(QuantityUnit.parse("ltr")).isEqualTo(QuantityUnit.LTR);
    assertThat(QuantityUnit.parse("mdi")).isEqualTo(QuantityUnit.MDI);
    assertThat(QuantityUnit.parse("ml")).isEqualTo(QuantityUnit.ML);
    assertThat(QuantityUnit.parse("ML")).isEqualTo(QuantityUnit.ML);
    assertThat(QuantityUnit.parse("kg")).isEqualTo(QuantityUnit.KG);
    assertThat(QuantityUnit.parse("stone")).isNull();
    assertThat(QuantityUnit.COUNT.drug()).isTrue();
    assertThat(QuantityUnit.KG.drug()).isFalse();
    assertThat(QuantityUnit.ML.wire()).isEqualTo("ml");
  }

  @Test
  void convertersKeepTheDatabaseLabels() {
    PackagingTypeConverter packs = new PackagingTypeConverter();
    assertThat(packs.convertToDatabaseColumn(null)).isNull();
    assertThat(packs.convertToDatabaseColumn(PackagingType.BOTTLE)).isEqualTo("Bottle");
    assertThat(packs.convertToEntityAttribute("Bottle")).isEqualTo(PackagingType.BOTTLE);
    assertThat(packs.convertToEntityAttribute(null)).isNull();

    DrugQuantityUnitConverter drugs = new DrugQuantityUnitConverter();
    assertThat(drugs.convertToDatabaseColumn(null)).isNull();
    assertThat(drugs.convertToDatabaseColumn(QuantityUnit.COUNT)).isEqualTo("count");
    assertThat(drugs.convertToEntityAttribute(null)).isEqualTo(QuantityUnit.COUNT);
    assertThat(drugs.convertToEntityAttribute("  ")).isEqualTo(QuantityUnit.COUNT);
    assertThat(drugs.convertToEntityAttribute("er")).isEqualTo(QuantityUnit.COUNT);
    assertThat(drugs.convertToEntityAttribute("ml")).isEqualTo(QuantityUnit.ML);
    assertThat(drugs.convertToEntityAttribute("kg")).isNull();
    assertThat(drugs.convertToEntityAttribute("stone")).isNull();

    FmcgQuantityUnitConverter fmcg = new FmcgQuantityUnitConverter();
    assertThat(fmcg.convertToDatabaseColumn(null)).isNull();
    assertThat(fmcg.convertToDatabaseColumn(QuantityUnit.KG)).isEqualTo("kg");
    assertThat(fmcg.convertToEntityAttribute("Pair")).isEqualTo(QuantityUnit.PAIR);
    assertThat(fmcg.convertToEntityAttribute("stone")).isNull();
    assertThat(fmcg.convertToEntityAttribute(null)).isNull();
  }
}
