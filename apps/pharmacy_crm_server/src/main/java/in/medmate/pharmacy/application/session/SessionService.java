package in.medmate.pharmacy.application.session;

import in.medmate.pharmacy.application.session.records.SessionOutput;
import in.medmate.pharmacy.shared.security.Principal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {

  @Transactional(readOnly = true)
  public SessionOutput current(Principal principal) {
    return new SessionOutput(principal.accountId());
  }
}
