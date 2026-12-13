package in.medmate.pharmacy.domain.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyText {

  private MoneyText() {}

  public static String scale2(BigDecimal amount) {
    if (amount == null) {
      return null;
    }
    return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
  }
}
