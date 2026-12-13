package in.medmate.pharmacy.application.system;

import in.medmate.pharmacy.application.system.records.SystemOutput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemService {

  @Transactional(readOnly = true)
  public SystemOutput describe() {
    return new SystemOutput("pharmacy-crm-server");
  }
}
