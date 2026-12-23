package in.medmate.pharmacy.infrastructure.cart;

import static org.assertj.core.api.Assertions.assertThat;

import in.medmate.pharmacy.application.cart.CartFees;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CartFeeConfigTest {

  @Test
  void defaultsAndConfiguredFees() {
    CartFeeProperties defaults = new CartFeeProperties(null, null, null, null, null);
    assertThat(defaults.handling()).isEqualByComparingTo("5.00");
    assertThat(defaults.platform()).isEqualByComparingTo("10.00");
    assertThat(defaults.tax()).isEqualByComparingTo("0.00");
    assertThat(defaults.cod()).isEqualByComparingTo("0.00");
    assertThat(defaults.instant()).isEqualByComparingTo("25.00");

    CartFees fees =
        new CartFeeConfig()
            .cartFees(
                new CartFeeProperties(
                    new BigDecimal("1.00"),
                    new BigDecimal("2.00"),
                    new BigDecimal("3.00"),
                    new BigDecimal("4.00"),
                    new BigDecimal("5.00")),
                true,
                new BigDecimal("5000"));
    assertThat(fees.handling()).isEqualByComparingTo("1.00");
    assertThat(fees.platform()).isEqualByComparingTo("2.00");
    assertThat(fees.tax()).isEqualByComparingTo("3.00");
    assertThat(fees.cod()).isEqualByComparingTo("4.00");
    assertThat(fees.online()).isTrue();
    assertThat(fees.codLimit()).isEqualByComparingTo("5000");
    assertThat(fees.instant()).isEqualByComparingTo("5.00");
  }
}
