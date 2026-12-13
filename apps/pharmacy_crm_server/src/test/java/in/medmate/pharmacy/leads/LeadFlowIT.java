package in.medmate.pharmacy.leads;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class LeadFlowIT {

  @DynamicPropertySource
  static void register(DynamicPropertyRegistry registry) {
    registry.add("app.security.bootstrap-token", () -> "it-bootstrap-token");
    registry.add("app.leads.rate-limit.max", () -> "2");
    registry.add("app.leads.rate-limit.window", () -> "1h");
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
  @Autowired private RecordingSmsSender sms;
  @Autowired private ObjectMapper json;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void publicPostIsListedAndCapped() throws Exception {
    jdbc.update("delete from website_leads");
    UUID oldId = UUID.randomUUID();
    jdbc.update(
        """
        insert into website_leads (
          id, site, type, status, created_at, name, client_ip
        ) values (?, 'nammamedmate', 'contact', 'new', now() - interval '2 hours', 'Old', '203.0.113.10')
        """,
        oldId);

    String firstId =
        body(postLead("203.0.113.10", contact(), null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.lead.status").value("new"))
                .andExpect(jsonPath("$.data.lead.phone").value("5551212"))
                .andExpect(jsonPath("$.data.lead.markedBy").value(nullValue()))
                .andReturn())
            .path("lead")
            .path("id")
            .asText();
    assertThat(count()).isEqualTo(2);

    postLead("203.0.113.10", honeypot(), null)
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));
    assertThat(count()).isEqualTo(2);

    String secondId =
        body(postLead("203.0.113.10", contact(), "not-a-token")
                .andExpect(status().isCreated())
                .andReturn())
            .path("lead")
            .path("id")
            .asText();
    assertThat(secondId).isNotEqualTo(firstId);
    postLead("203.0.113.10", contact(), null)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
        .andExpect(jsonPath("$.message").value("Too many leads were sent."));
    assertThat(count()).isEqualTo(3);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from website_leads where phone = ?", Integer.class, "5551212"))
        .isEqualTo(2);

    String partnerId =
        body(postLead("203.0.113.11", partner(), null).andExpect(status().isCreated()).andReturn())
            .path("lead")
            .path("id")
            .asText();

    String admin = admin();
    String accountId =
        body(mvc.perform(get("/session").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andReturn())
            .path("accountId")
            .asText();
    mvc.perform(get("/api/v1/leads").header("Authorization", "Bearer " + admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(25))
        .andExpect(jsonPath("$.data.total").value(4))
        .andExpect(jsonPath("$.data.leads[0].id").value(partnerId))
        .andExpect(jsonPath("$.data.leads[0].email").value(nullValue()));
    mvc.perform(
            get("/api/v1/leads")
                .header("Authorization", "Bearer " + admin)
                .param("page", "1")
                .param("size", "1")
                .param("site", "medmatepharmacy"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.leads[0].id").value(partnerId));
    mvc.perform(get("/api/v1/leads/" + firstId).header("Authorization", "Bearer " + admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.lead.message").value("Need help"))
        .andExpect(jsonPath("$.data.lead.email").value("person@example.com"));
    mvc.perform(
            patch("/api/v1/leads/" + firstId)
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"contacted\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.lead.status").value("contacted"))
        .andExpect(jsonPath("$.data.lead.markedBy").value(accountId))
        .andExpect(jsonPath("$.data.lead.markedAt").isNotEmpty());
    mvc.perform(
            get("/api/v1/leads")
                .header("Authorization", "Bearer " + admin)
                .param("status", "contacted"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.leads[0].id").value(firstId));
    mvc.perform(
            patch("/api/v1/leads/" + firstId)
                .header("Authorization", "Bearer " + admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"new\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.lead.status").value("new"));

    mvc.perform(get("/api/v1/leads")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/leads").header("Authorization", "Bearer not-a-token"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            get("/api/v1/leads/" + UUID.randomUUID()).header("Authorization", "Bearer " + admin))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Lead was not found"));
    mvc.perform(post("/api/v1/leads").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Lead is not valid"));
    mvc.perform(
            get("/api/v1/leads")
                .header("Authorization", "Bearer " + admin)
                .param("page", "2147483647")
                .param("size", "2"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Page is not valid"));
    mvc.perform(
            get("/api/v1/leads").header("Authorization", "Bearer " + admin).param("size", "101"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Page is not valid"));
    mvc.perform(
            get("/api/v1/leads")
                .header("Authorization", "Bearer " + admin)
                .param("status", "closed"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Status is not valid"));
    mvc.perform(
            get("/api/v1/leads").header("Authorization", "Bearer " + admin).param("site", "other"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Site is not valid"));
    mvc.perform(
            get("/api/v1/leads").header("Authorization", "Bearer " + admin).param("type", "nope"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Form is not valid"));
    assertThat(oldId).isNotNull();
  }

  private org.springframework.test.web.servlet.ResultActions postLead(
      String ip, String payload, String token) throws Exception {
    MockHttpServletRequestBuilder request =
        post("/api/v1/leads")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload)
            .with(
                builder -> {
                  builder.setRemoteAddr(ip);
                  return builder;
                });
    if (token != null) {
      request.header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
    return mvc.perform(request);
  }

  private int count() {
    return jdbc.queryForObject("select count(*) from website_leads", Integer.class);
  }

  private String contact() {
    return """
        {
          "site": "nammamedmate",
          "type": "contact",
          "name": "Example Person",
          "phone": "5551212",
          "email": "person@example.com",
          "subject": "Order issue",
          "message": "Need help",
          "companyWebsite": ""
        }
        """;
  }

  private String partner() {
    return """
        {
          "site": "medmatepharmacy",
          "type": "pharmacy-partner",
          "name": "Example Partner",
          "phone": "6000000000",
          "pharmacyName": "Example Pharmacy",
          "area": "Indiranagar",
          "city": "Bengaluru",
          "plan": "Growth",
          "preferredTime": "Morning",
          "consent": true
        }
        """;
  }

  private String honeypot() {
    return """
        {
          "site": "nammamedmate",
          "type": "contact",
          "name": "Example Person",
          "email": "person@example.com",
          "subject": "Order issue",
          "message": "Need help",
          "companyWebsite": "%s"
        }
        """
        .formatted("x".repeat(201));
  }

  private String admin() throws Exception {
    String phone = phone();
    mvc.perform(
            post("/auth/admin-bootstrap")
                .header("Authorization", "Bearer it-bootstrap-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}"))
        .andExpect(status().isOk());
    mvc.perform(
            post("/auth/otp/send")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + phone
                        + "\",\"accountType\":\"admin\",\"purpose\":\"login\"}"))
        .andExpect(status().isOk());
    String code = sms.lastCode("+91" + phone, "login");
    return body(mvc.perform(
                post("/auth/otp/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"phone\":\""
                            + phone
                            + "\",\"accountType\":\"admin\",\"purpose\":\"login\",\"code\":\""
                            + code
                            + "\"}"))
            .andExpect(status().isOk())
            .andReturn())
        .path("accessToken")
        .asText();
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private static String phone() {
    long value = Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L);
    return "9" + "%09d".formatted(value);
  }
}
