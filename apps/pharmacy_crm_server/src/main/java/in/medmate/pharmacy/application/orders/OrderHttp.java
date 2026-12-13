package in.medmate.pharmacy.application.orders;

import in.medmate.pharmacy.domain.orders.OrderRules;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.function.Supplier;

public final class OrderHttp {

  OrderHttp() {}

  public static void check(Runnable call) {
    try {
      call.run();
    } catch (OrderRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  public static <T> T get(Supplier<T> call) {
    try {
      return call.get();
    } catch (OrderRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
