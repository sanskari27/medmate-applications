package in.medmate.pharmacy.application.support;

import java.util.UUID;

public interface SupportEvents {

  void caseUpdated(UUID caseId, UUID pharmacyId, UUID openedBy);

  void messageCreated(UUID caseId, UUID pharmacyId, UUID openedBy);
}
