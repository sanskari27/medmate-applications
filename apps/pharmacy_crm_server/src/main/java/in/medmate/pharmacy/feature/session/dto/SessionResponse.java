package in.medmate.pharmacy.feature.session.dto;

import in.medmate.pharmacy.application.session.records.SessionOutput;
import java.util.UUID;

public record SessionResponse(UUID accountId) {

  public static SessionResponse from(SessionOutput output) {
    return new SessionResponse(output.accountId());
  }
}
