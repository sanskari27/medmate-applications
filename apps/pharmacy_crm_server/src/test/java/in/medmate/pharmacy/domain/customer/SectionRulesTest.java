package in.medmate.pharmacy.domain.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SectionRulesTest {

  @Test
  void aSectionIsContent() {
    new SectionRules();
    SectionRules.Draft draft = SectionRules.section(section(null, null, null));
    assertThat(draft.title()).isEqualTo("Seasonal");
    assertThat(draft.titleKey()).isEqualTo("seasonal");
    assertThat(draft.position()).isZero();
    assertThat(draft.published()).isFalse();
    assertThat(draft.categories()).isEmpty();

    Map<String, Object> full =
        section(1, true, List.of(category(" Pain ", List.of(" https://cdn.example/a.png "))));
    SectionRules.Draft saved = SectionRules.section(full);
    assertThat(saved.position()).isEqualTo(1);
    assertThat(saved.published()).isTrue();
    assertThat(saved.categories().get(0).name()).isEqualTo("Pain");
    assertThat(saved.categories().get(0).images().get(0).url())
        .isEqualTo("https://cdn.example/a.png");
    assertThat(
            SectionRules.section(section(0, false, List.of(category("Pain", null)))).categories())
        .hasSize(1);
    assertThat(SectionRules.section(section(new BigDecimal("10000"), false, List.of())).position())
        .isEqualTo(10000);
  }

  @Test
  void sectionFieldsAreChecked() {
    invalid(section(null, null, null, " "), SectionRules.NAME_REQUIRED);
    invalid(section(null, null, null, 1), SectionRules.NAME_REQUIRED);
    invalid(section(null, null, null, "a".repeat(81)), SectionRules.NAME_INVALID);
    invalid(section("no", null, null), SectionRules.POSITION);
    invalid(section(Double.NaN, null, null), SectionRules.POSITION);
    invalid(section(1.5, null, null), SectionRules.POSITION);
    invalid(section(-1, null, null), SectionRules.POSITION);
    invalid(section(10001, null, null), SectionRules.POSITION);
    invalid(section(0, "yes", null), SectionRules.PUBLISHED);
    invalid(section(0, false, "Pain"), SectionRules.CATEGORY);
    invalid(section(0, false, tooMany()), SectionRules.TOO_MANY);
    invalid(section(0, false, List.of("Pain")), SectionRules.CATEGORY_INVALID);
    invalid(section(0, false, List.of(category(" ", null))), SectionRules.CATEGORY_INVALID);
    Map<String, Object> missingName = new java.util.LinkedHashMap<>();
    missingName.put("images", List.of());
    invalid(section(0, false, List.of(missingName)), SectionRules.CATEGORY_INVALID);
    invalid(
        section(0, false, List.of(category("a".repeat(81), null))), SectionRules.CATEGORY_INVALID);
    invalid(
        section(0, false, List.of(category("Pain", null), category(" pain ", null))),
        SectionRules.CATEGORY_TAKEN);
    Map<String, Object> images = category("Pain", "no");
    invalid(section(0, false, List.of(images)), SectionRules.IMAGE);
    invalid(
        section(0, false, List.of(category("Pain", tooManyImages()))),
        SectionRules.TOO_MANY_IMAGES);
    invalid(section(0, false, List.of(category("Pain", List.of(" ")))), SectionRules.IMAGE);
    invalid(section(0, false, List.of(category("Pain", List.of(1)))), SectionRules.IMAGE);
    invalid(
        section(0, false, List.of(category("Pain", List.of("a".repeat(501))))), SectionRules.IMAGE);
  }

  private static Map<String, Object> section(Object position, Object published, Object categories) {
    return section(position, published, categories, " Seasonal ");
  }

  private static Map<String, Object> section(
      Object position, Object published, Object categories, Object title) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("title", title);
    body.put("position", position);
    body.put("published", published);
    body.put("categories", categories);
    return body;
  }

  private static Map<String, Object> category(String name, Object images) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", name);
    body.put("images", images);
    return body;
  }

  private static List<Map<String, Object>> tooMany() {
    List<Map<String, Object>> rows = new ArrayList<>();
    for (int index = 0; index < 13; index++) {
      rows.add(category("C" + index, null));
    }
    return rows;
  }

  private static List<String> tooManyImages() {
    return List.of("a", "b", "c", "d", "e", "f", "g");
  }

  private static void invalid(Map<String, Object> body, String message) {
    assertThatThrownBy(() -> SectionRules.section(body))
        .isInstanceOf(Invalid.class)
        .hasMessage(message);
  }
}
