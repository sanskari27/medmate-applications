package in.medmate.pharmacy;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.medmate.pharmacy.application.identity.ports.AccountDirectory;
import in.medmate.pharmacy.infrastructure.security.AccessTokenCodec;
import in.medmate.pharmacy.shared.security.AccountKind;
import in.medmate.pharmacy.shared.security.Principal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class PharmacyCrmApplicationIT {

  @DynamicPropertySource
  static void register(DynamicPropertyRegistry registry) {
    registry.add("app.cors.origins", () -> "https://partner.medmate.in");
    if (System.getenv("SPRING_DATASOURCE_URL") != null) {
      return;
    }
    if ("testcontainers".equals(System.getenv("PHARMACY_CRM_IT_DATABASE"))) {
      PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
      postgres.start();
      registry.add("spring.datasource.url", postgres::getJdbcUrl);
      registry.add("spring.datasource.username", postgres::getUsername);
      registry.add("spring.datasource.password", postgres::getPassword);
      return;
    }
    registry.add(
        "spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:5433/pharmacy_crm_server");
    registry.add("spring.datasource.username", () -> "postgres");
    registry.add("spring.datasource.password", () -> "postgres");
  }

  @Autowired private MockMvc mvc;

  @Autowired private DataSource dataSource;

  @Autowired private AccessTokenCodec tokens;

  @MockitoBean private AccountDirectory accounts;

  @Test
  void homeIsPublic() throws Exception {
    mvc.perform(get("/").header("Origin", "https://partner.medmate.in"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.name").value("pharmacy-crm-server"));
  }

  @Test
  void sessionRejectsAMissingToken() throws Exception {
    mvc.perform(get("/session"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
        .andExpect(jsonPath("$.message").value("Sign in to continue."));
  }

  @Test
  void sessionReturnsTheLoadedAccount() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(accounts.signedIn(accountId, 0))
        .thenReturn(new Principal(accountId, AccountKind.CUSTOMER, null));
    mvc.perform(
            get("/session")
                .header("Authorization", "Bearer " + tokens.issue(accountId, 0, UUID.randomUUID())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.accountId").value(accountId.toString()));
  }

  @Test
  void unknownRouteIsNotFoundAfterSignIn() throws Exception {
    UUID accountId = UUID.randomUUID();
    when(accounts.signedIn(accountId, 0))
        .thenReturn(new Principal(accountId, AccountKind.ADMIN, null));
    mvc.perform(
            get("/missing")
                .header("Authorization", "Bearer " + tokens.issue(accountId, 0, UUID.randomUUID())))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  void postHomeIsRejected() throws Exception {
    mvc.perform(post("/"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
  }

  @Test
  void healthIsPublicAndPrometheusIsNot() throws Exception {
    mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
  }

  @Test
  void shedlockTableExists() throws Exception {
    try (Connection connection = dataSource.getConnection();
        PreparedStatement statement = connection.prepareStatement("select name from shedlock")) {
      statement.executeQuery();
    }
  }
}
