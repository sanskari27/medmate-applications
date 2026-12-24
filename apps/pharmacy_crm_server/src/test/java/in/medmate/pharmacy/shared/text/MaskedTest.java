package in.medmate.pharmacy.shared.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MaskedTest {

  @Test
  void keepsTheEndOfALongNumberAndHidesAShortOne() {
    assertThat(new Masked()).isNotNull();
    assertThat(Masked.tail("123456789012")).isEqualTo("•••• 9012");
    assertThat(Masked.tail(" ABCDE1234F ")).isEqualTo("•••• 234F");
    assertThat(Masked.tail("1234567")).isEqualTo("••••");
    assertThat(Masked.tail(" ")).isNull();
    assertThat(Masked.tail(null)).isNull();
  }

  @Test
  void aUpiIdKeepsTheStartOfTheNameAndItsHandle() {
    assertThat(Masked.upi(" ravi.k@okaxis ")).isEqualTo("ra•••@okaxis");
    assertThat(Masked.upi("rav@okaxis")).isEqualTo("r•••@okaxis");
    assertThat(Masked.upi("r@okaxis")).isEqualTo("•••@okaxis");
    assertThat(Masked.upi("no handle")).isEqualTo("•••• ndle");
    assertThat(Masked.upi(null)).isNull();
  }
}
