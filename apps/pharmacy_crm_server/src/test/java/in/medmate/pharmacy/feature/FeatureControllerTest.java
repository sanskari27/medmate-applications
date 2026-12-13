package in.medmate.pharmacy.feature;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy.application.session.SessionService;
import in.medmate.pharmacy.application.session.records.SessionOutput;
import in.medmate.pharmacy.application.system.SystemService;
import in.medmate.pharmacy.application.system.records.SystemOutput;
import in.medmate.pharmacy.feature.session.SessionController;
import in.medmate.pharmacy.feature.system.SystemController;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import in.medmate.pharmacy.shared.web.GlobalExceptionHandler;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
    controllers = {SystemController.class, SessionController.class},
    excludeAutoConfiguration = {
      SecurityAutoConfiguration.class,
      SecurityFilterAutoConfiguration.class,
      UserDetailsServiceAutoConfiguration.class
    })
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class FeatureControllerTest {

  @Autowired private MockMvc mvc;

  @MockitoBean private SystemService system;

  @MockitoBean private SessionService sessions;

  @AfterEach
  void clear() {
    CurrentPrincipal.clear();
  }

  @Test
  void homeWrapsTheServiceName() throws Exception {
    when(system.describe()).thenReturn(new SystemOutput("pharmacy-crm-server"));
    mvc.perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.name").value("pharmacy-crm-server"))
        .andExpect(jsonPath("$.code").doesNotExist());
  }

  @Test
  void sessionRequiresAPrincipal() throws Exception {
    mvc.perform(get("/session"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
  }

  @Test
  void sessionReturnsTheAccount() throws Exception {
    UUID accountId = UUID.randomUUID();
    CurrentPrincipal.set(new Principal(accountId, AccountKind.ADMIN, null));
    when(sessions.current(org.mockito.ArgumentMatchers.any()))
        .thenReturn(new SessionOutput(accountId));
    mvc.perform(get("/session"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.accountId").value(accountId.toString()));
  }

  @Test
  void sessionServiceFailureStaysInTheEnvelope() throws Exception {
    CurrentPrincipal.set(new Principal(UUID.randomUUID(), AccountKind.ADMIN, null));
    when(sessions.current(org.mockito.ArgumentMatchers.any()))
        .thenThrow(ApiException.forbidden("No access."));
    mvc.perform(get("/session"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("No access."));
  }
}
