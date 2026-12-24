package in.medmate.pharmacy.application.riders;

import in.medmate.pharmacy.domain.audit.AuditRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.riders.RiderRules;
import in.medmate.pharmacy.domain.riders.RiderRules.Conflict;
import in.medmate.pharmacy.domain.riders.RiderRules.Denied;
import in.medmate.pharmacy.domain.riders.RiderRules.Invalid;
import in.medmate.pharmacy.domain.riders.RiderRules.Limited;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.function.Supplier;

final class RiderHttp {

  RiderHttp() {}

  static Principal staff(StaffRight right) {
    Principal actor = CurrentPrincipal.require();
    if (!right.allows(actor)) {
      throw ApiException.forbidden(RiderRules.STAFF_ACCESS);
    }
    return actor;
  }

  static String viewReason(String raw) {
    try {
      return AuditRules.reason(raw);
    } catch (AuditRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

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
