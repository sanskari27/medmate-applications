package in.medmate.pharmacy.shared.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GstinTest {

  private static final String KARNATAKA = "29ABCDE1234F1Z5";
  private static final String MAHARASHTRA = "27ABCDE1234F1Z9";

  @Test
  void onlyTwoKnownStatesThatDifferAreInterstate() {
    assertThat(new Gstin()).isNotNull();
    assertThat(Gstin.otherState(MAHARASHTRA, KARNATAKA)).isTrue();
    assertThat(Gstin.otherState(KARNATAKA, KARNATAKA)).isFalse();
    assertThat(Gstin.otherState(null, KARNATAKA)).isFalse();
    assertThat(Gstin.otherState(KARNATAKA, null)).isFalse();
    assertThat(Gstin.otherState(" ", KARNATAKA)).isFalse();
    assertThat(Gstin.otherState(KARNATAKA, "")).isFalse();
  }
}
