package in.medmate.pharmacy.feature.session;

import in.medmate.pharmacy.application.session.SessionService;
import in.medmate.pharmacy.feature.session.dto.SessionResponse;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.web.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Session")
public class SessionController {

  private final SessionService sessions;

  public SessionController(SessionService sessions) {
    this.sessions = sessions;
  }

  @GetMapping("/session")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<ApiResponse<SessionResponse>> current() {
    Principal me = CurrentPrincipal.require();
    return ResponseEntity.ok(ApiResponse.ok(SessionResponse.from(sessions.current(me))));
  }
}
