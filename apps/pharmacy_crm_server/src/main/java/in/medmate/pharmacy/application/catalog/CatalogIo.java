package in.medmate.pharmacy.application.catalog;

import in.medmate.pharmacy.domain.catalog.CatalogRules;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.Principal;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;

public final class CatalogIo {

  static final String UNAVAILABLE =
      "The medicine catalog could not finish this request. Try again in a moment.";

  private static final Logger log = LoggerFactory.getLogger(CatalogIo.class);

  private CatalogIo() {}

  public static void require(StaffRight right, Principal principal) {
    if (!right.allows(principal)) {
      throw ApiException.forbidden("This action is not allowed.");
    }
  }

  public static <T> T parse(Supplier<T> call) {
    try {
      return call.get();
    } catch (CatalogRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  public static void check(Runnable call) {
    parse(
        () -> {
          call.run();
          return Boolean.TRUE;
        });
  }

  public static ApiException fail(DataAccessException failure) {
    // The database message can include SQL bind values.
    log.error(
        "catalog query failed requestId={} type={}",
        MDC.get("request_id"),
        failure.getClass().getSimpleName());
    return ApiException.unavailable(UNAVAILABLE);
  }
}
