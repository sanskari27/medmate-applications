package in.medmate.pharmacy.application.approvals;

import in.medmate.pharmacy.domain.approvals.ReasonCodes;
import in.medmate.pharmacy.domain.approvals.ReasonCodes.Reason;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import java.util.List;

/** The reason codes for the routes and for the app. */
public final class Reasons {

  /**
   * @param told what the customer or the rider reads, null where nobody outside reads anything
   */
  public record Code(String code, String label, String told) {}

  public record Area(String area, List<Code> codes) {}

  Reasons() {}

  public static List<Area> all() {
    if (StaffRight.keys(CurrentPrincipal.require()).isEmpty()) {
      throw ApiException.forbidden("Reason codes are not available");
    }
    return ReasonCodes.all().stream()
        .map(
            area ->
                new Area(
                    area.area(),
                    area.codes().stream()
                        .map(code -> new Code(code.code(), code.label(), code.told()))
                        .toList()))
        .toList();
  }

  /**
   * @param area one of the constants of {@link ReasonCodes}
   */
  public static Reason require(String area, String code, String note) {
    try {
      return ReasonCodes.check(area, code, note);
    } catch (ReasonCodes.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }
}
