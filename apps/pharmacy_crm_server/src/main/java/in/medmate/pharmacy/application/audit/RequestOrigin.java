package in.medmate.pharmacy.application.audit;

import in.medmate.pharmacy.domain.audit.StaffAuditRow.Origin;
import org.slf4j.MDC;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** The request id and client address of the running request. Empty for work on a timer. */
public final class RequestOrigin {

  RequestOrigin() {}

  public static Origin current() {
    // Tomcat has already replaced the address of Caddy with the one that Caddy forwards.
    String address =
        RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request
            ? request.getRequest().getRemoteAddr()
            : null;
    return new Origin(MDC.get("request_id"), address);
  }
}
