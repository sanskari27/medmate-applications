package in.medmate.pharmacy.application.support;

import java.util.UUID;

public interface SupportEvents {

  void caseUpdated(UUID caseId, UUID pharmacyId, UUID openedBy);

  void messageCreated(UUID caseId, UUID pharmacyId, UUID openedBy);

  /** Closes the live connections of this person, because the access or a role ended. */
  void signedOut(UUID accountId);
}
