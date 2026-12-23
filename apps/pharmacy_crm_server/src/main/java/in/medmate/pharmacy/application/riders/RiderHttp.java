package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.domain.riders.RiderRules.Conflict;
import in.medmate.pharmacy.domain.riders.RiderRules.Denied;
import in.medmate.pharmacy.domain.riders.RiderRules.Invalid;
import in.medmate.pharmacy.domain.riders.RiderRules.Limited;
import in.medmate.pharmacy.shared.exception.ApiException;
import java.util.function.Supplier;

final class RiderHttp {

  RiderHttp() {}

  static void run(Runnable call) {
    get(
        () -> {
          call.run();
          return Boolean.TRUE;
        });
  }

  static <T> T get(Supplier<T> call) {
    try {
      return call.get();
    } catch (Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    } catch (Conflict conflict) {
      throw ApiException.conflict(conflict.getMessage());
    } catch (Denied denied) {
      throw ApiException.forbidden(denied.getMessage());
    } catch (Limited limited) {
      throw ApiException.tooManyRequests(limited.getMessage());
    }
  }
}
