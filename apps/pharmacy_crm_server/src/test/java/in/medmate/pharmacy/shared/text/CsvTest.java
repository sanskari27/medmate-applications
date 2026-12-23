package in.medmate.pharmacy.shared.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CsvTest {

  @Test
  void aFormulaBecomesText() {
    new Csv();
    assertThat(Csv.cell("=HYPERLINK(\"x\")")).isEqualTo("\"'=HYPERLINK(\"\"x\"\")\"");
    assertThat(Csv.cell("@cmd")).isEqualTo("'@cmd");
    assertThat(Csv.cell("+91 98")).isEqualTo("'+91 98");
    assertThat(Csv.cell("+919800011122")).isEqualTo("+919800011122");
    assertThat(Csv.cell("-12.50")).isEqualTo("-12.50");
    assertThat(Csv.cell(null)).isEmpty();
    assertThat(Csv.cell("a,b")).isEqualTo("\"a,b\"");
    assertThat(Csv.cell("a\nb")).isEqualTo("\"a\nb\"");
    assertThat(Csv.cell("a\rb")).isEqualTo("\"a\rb\"");
  }
}
