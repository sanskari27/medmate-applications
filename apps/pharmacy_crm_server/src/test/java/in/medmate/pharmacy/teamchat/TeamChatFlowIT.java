package in.medmate.pharmacy.teamchat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.TestAdmins;
import in.medmate.pharmacy.domain.teamchat.TeamChatRules;
import in.medmate.pharmacy.infrastructure.identity.RecordingSmsSender;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
class TeamChatFlowIT {

  @DynamicPropertySource
  static void register(DynamicPropertyRegistry registry) {
    registry.add("app.security.bootstrap-token", () -> "it-bootstrap-token");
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

  @BeforeEach
  void reset() {
    jdbc.update("delete from otp_dispatch");
    jdbc.update("delete from team_chat_receipt");
    jdbc.update("delete from team_chat_message");
    jdbc.update("delete from team_chat_member");
    jdbc.update("delete from team_chat_thread where kind <> 'team'");
  }

  @Test
  void staffChatInTheTeamRoomADirectThreadAndAGroup() throws Exception {
    String admin = admin();
    String financePhone = phone();
    mvc.perform(
            post("/staff")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + financePhone
                        + "\",\"displayName\":\"Nia\",\"email\":\"nia@medmate.example\",\"subtypes\":[\"finance\"]}"))
        .andExpect(status().isCreated());
    String finance = token(financePhone, "staff", "login");
    String financeId = accountId(financePhone);
    mvc.perform(get("/api/v1/team-chat/threads").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/team-chat/people").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/team-chat/people")).andExpect(status().isUnauthorized());

    String ownerPhone = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(ownerPhone, "pharmacy", "signup")))
        .andExpect(status().isOk());
    String owner = verify(ownerPhone, "pharmacy", "signup").path("accessToken").asText();
    mvc.perform(get("/api/v1/team-chat/people").header(HttpHeaders.AUTHORIZATION, bearer(owner)))
        .andExpect(status().isForbidden());

    String teamId = TeamChatRules.TEAM_ID.toString();
    mvc.perform(
            multipart("/api/v1/team-chat/threads/" + teamId + "/messages")
                .param("text", "Need the payout file")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.body").value("Need the payout file"));

    mvc.perform(
            get("/api/v1/team-chat/threads/" + teamId + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].body").value("Need the payout file"));

    mvc.perform(
            post("/api/v1/team-chat/threads/" + teamId + "/read")
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk());

    JsonNode teamMessages =
        body(
            mvc.perform(
                    get("/api/v1/team-chat/threads/" + teamId + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andReturn());
    assertThat(teamMessages.get(0).path("seenCount").asInt()).isGreaterThanOrEqualTo(1);

    String directId =
        body(mvc.perform(
                    post("/api/v1/team-chat/direct")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"" + financeId + "\"}"))
                .andExpect(status().isOk())
                .andReturn())
            .path("id")
            .asText();

    MockMultipartFile file =
        new MockMultipartFile("file", "payouts.pdf", "application/pdf", "pdf-bytes".getBytes());
    String messageId =
        body(mvc.perform(
                    multipart("/api/v1/team-chat/threads/" + directId + "/messages")
                        .file(file)
                        .param("text", "here")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fileName").value("payouts.pdf"))
                .andReturn())
            .path("id")
            .asText();

    mvc.perform(
            get("/api/v1/team-chat/messages/" + messageId + "/file")
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk())
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    org.hamcrest.Matchers.containsString("payouts.pdf")));

    mvc.perform(
            patch("/api/v1/team-chat/messages/" + messageId)
                .header(HttpHeaders.AUTHORIZATION, bearer(finance))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"no\"}"))
        .andExpect(status().isForbidden());

    mvc.perform(
            patch("/api/v1/team-chat/messages/" + messageId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"here now\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.body").value("here now"))
        .andExpect(jsonPath("$.data.editedAt").isNotEmpty());

    mvc.perform(
            get("/api/v1/team-chat/search?q=here")
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].messageId").value(messageId));

    mvc.perform(
            delete("/api/v1/team-chat/messages/" + messageId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.deleted").value(true));

    mvc.perform(
            get("/api/v1/team-chat/search?q=here")
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").isEmpty());

    String groupId =
        body(mvc.perform(
                    post("/api/v1/team-chat/groups")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                            "{\"name\":\"Night shift\",\"memberIds\":[\"" + financeId + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Night shift"))
                .andReturn())
            .path("id")
            .asText();

    mvc.perform(
            multipart("/api/v1/team-chat/threads/" + groupId + "/messages")
                .param("text", " ")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isBadRequest());

    String salesPhone = phone();
    mvc.perform(
            post("/staff")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + salesPhone
                        + "\",\"displayName\":\"Sam\",\"email\":\"sam@medmate.example\",\"subtypes\":[\"sales\"]}"))
        .andExpect(status().isCreated());
    String sales = token(salesPhone, "staff", "login");
    mvc.perform(
            get("/api/v1/team-chat/threads/" + groupId + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(sales)))
        .andExpect(status().isNotFound());

    mvc.perform(get("/api/v1/team-chat/threads").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].name").value("Team"));
  }

  @Test
  void membersChangeAGroupAndTheLastPersonLeavingDeletesIt() throws Exception {
    String admin = admin();
    String financePhone = phone();
    mvc.perform(
            post("/staff")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + financePhone
                        + "\",\"displayName\":\"Nia\",\"email\":\"nia@medmate.example\",\"subtypes\":[\"finance\"]}"))
        .andExpect(status().isCreated());
    String finance = token(financePhone, "staff", "login");
    String financeId = accountId(financePhone);
    String salesPhone = phone();
    mvc.perform(
            post("/staff")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + salesPhone
                        + "\",\"displayName\":\"Sam\",\"email\":\"sam@medmate.example\",\"subtypes\":[\"sales\"]}"))
        .andExpect(status().isCreated());
    String sales = token(salesPhone, "staff", "login");
    String salesId = accountId(salesPhone);
    String adminId = accountIdFromToken(admin);

    mvc.perform(
            post("/api/v1/team-chat/direct")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + adminId + "\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/v1/team-chat/direct")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"nope\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/v1/team-chat/groups")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\" \"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/team-chat/search?q=").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isBadRequest());

    String groupId =
        body(mvc.perform(
                    post("/api/v1/team-chat/groups")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Night shift\"}"))
                .andExpect(status().isOk())
                .andReturn())
            .path("id")
            .asText();

    mvc.perform(
            post("/api/v1/team-chat/groups/" + TeamChatRules.TEAM_ID + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + financeId + "\"}"))
        .andExpect(status().isBadRequest());

    mvc.perform(
            post("/api/v1/team-chat/groups/" + groupId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + financeId + "\"}"))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/v1/team-chat/groups/" + groupId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + salesId + "\"}"))
        .andExpect(status().isOk());

    MockMultipartFile onlyFile =
        new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
    String fileMessage =
        body(mvc.perform(
                    multipart("/api/v1/team-chat/threads/" + groupId + "/messages")
                        .file(onlyFile)
                        .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fileName").value("notes.txt"))
                .andReturn())
            .path("id")
            .asText();

    mvc.perform(
            get("/api/v1/team-chat/search?q=notes")
                .header(HttpHeaders.AUTHORIZATION, bearer(sales)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].messageId").value(fileMessage));

    mvc.perform(
            patch("/api/v1/team-chat/messages/" + fileMessage)
                .header(HttpHeaders.AUTHORIZATION, bearer(finance))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"\"}"))
        .andExpect(status().isOk());

    mvc.perform(
            get("/api/v1/team-chat/messages/" + fileMessage + "/file")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());

    mvc.perform(
            delete("/api/v1/team-chat/groups/" + groupId + "/members/" + salesId)
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk());
    mvc.perform(
            get("/api/v1/team-chat/threads/" + groupId + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(sales)))
        .andExpect(status().isNotFound());
    mvc.perform(
            get("/api/v1/team-chat/messages/" + fileMessage + "/file")
                .header(HttpHeaders.AUTHORIZATION, bearer(sales)))
        .andExpect(status().isNotFound());

    mvc.perform(
            delete("/api/v1/team-chat/messages/" + fileMessage)
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk());
    mvc.perform(
            get("/api/v1/team-chat/messages/" + fileMessage + "/file")
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isNotFound());
    mvc.perform(
            patch("/api/v1/team-chat/messages/" + fileMessage)
                .header(HttpHeaders.AUTHORIZATION, bearer(finance))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"body\":\"again\"}"))
        .andExpect(status().isBadRequest());

    mvc.perform(
            delete("/api/v1/team-chat/groups/" + groupId + "/members/" + financeId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());
    mvc.perform(
            delete("/api/v1/team-chat/groups/" + groupId + "/members/" + adminId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());
    mvc.perform(
            get("/api/v1/team-chat/threads/" + groupId + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isNotFound());

    mvc.perform(
            multipart("/api/v1/team-chat/threads/" + TeamChatRules.TEAM_ID + "/messages")
                .file(
                    new MockMultipartFile(
                        "file",
                        "big.bin",
                        "application/octet-stream",
                        new byte[10 * 1024 * 1024 + 1]))
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().is4xxClientError());
    mvc.perform(
            multipart("/api/v1/team-chat/threads/" + TeamChatRules.TEAM_ID + "/messages")
                .file(
                    new MockMultipartFile(
                        "file", "empty.bin", "application/octet-stream", new byte[0]))
                .param("text", "with empty file")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());
  }

  @Test
  void coversTheRemainingChatChecks() throws Exception {
    String admin = admin();
    String financePhone = phone();
    mvc.perform(
            post("/staff")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + financePhone
                        + "\",\"displayName\":\"Nia\",\"email\":\"nia@medmate.example\",\"subtypes\":[\"finance\"]}"))
        .andExpect(status().isCreated());
    String finance = token(financePhone, "staff", "login");
    String financeId = accountId(financePhone);
    mvc.perform(
            get("/api/v1/team-chat/threads/" + TeamChatRules.TEAM_ID + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(0));
    String pharmacistPhone = phone();
    mvc.perform(
            post("/staff")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"phone\":\""
                        + pharmacistPhone
                        + "\",\"displayName\":\"Pat\",\"email\":\"pat@medmate.example\",\"subtypes\":[\"pharmacist\"]}"))
        .andExpect(status().isCreated());
    String pharmacistId = accountId(pharmacistPhone);
    jdbc.update(
        "update account set display_name = null where id = ?", UUID.fromString(pharmacistId));
    jdbc.update("update account set display_name = '' where id = ?", UUID.fromString(financeId));

    mvc.perform(get("/api/v1/team-chat/people").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[?(@.displayName=='Staff')]").exists());

    String teamId = TeamChatRules.TEAM_ID.toString();
    String textId =
        body(mvc.perform(
                    multipart("/api/v1/team-chat/threads/" + teamId + "/messages")
                        .param("text", "plain")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andReturn())
            .path("id")
            .asText();
    mvc.perform(
            get("/api/v1/team-chat/messages/" + textId + "/file")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isNotFound());
    mvc.perform(
            post("/api/v1/team-chat/threads/" + teamId + "/read")
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/v1/team-chat/threads/" + teamId + "/read")
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk());
    mvc.perform(
            delete("/api/v1/team-chat/messages/" + textId)
                .header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isForbidden());
    mvc.perform(
            delete("/api/v1/team-chat/messages/" + textId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());
    mvc.perform(get("/api/v1/team-chat/threads").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].preview").value("Message deleted"));

    String directId =
        body(mvc.perform(
                    post("/api/v1/team-chat/direct")
                        .header(HttpHeaders.AUTHORIZATION, bearer(finance))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"" + accountIdFromToken(admin) + "\"}"))
                .andExpect(status().isOk())
                .andReturn())
            .path("id")
            .asText();
    mvc.perform(
            post("/api/v1/team-chat/direct")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + financeId + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value(directId));

    mvc.perform(
            post("/api/v1/team-chat/groups")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/v1/team-chat/groups")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Solo\"}"))
        .andExpect(status().isOk());
    String groupId =
        body(mvc.perform(
                    post("/api/v1/team-chat/groups")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ops\",\"memberIds\":[\"" + financeId + "\"]}"))
                .andExpect(status().isOk())
                .andReturn())
            .path("id")
            .asText();
    mvc.perform(
            post("/api/v1/team-chat/groups/" + groupId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + financeId + "\"}"))
        .andExpect(status().isOk());
    mvc.perform(
            delete("/api/v1/team-chat/groups/" + groupId + "/members/" + UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isNotFound());

    mvc.perform(
            multipart("/api/v1/team-chat/threads/" + groupId + "/messages")
                .file(new MockMultipartFile("file", "plain.txt", null, "hello".getBytes()))
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());
    MockMultipartFile unnamed =
        new MockMultipartFile("file", "folder/notes.txt", " ", "hello".getBytes());
    String fileId =
        body(mvc.perform(
                    multipart("/api/v1/team-chat/threads/" + groupId + "/messages")
                        .file(unnamed)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fileName").value("notes.txt"))
                .andReturn())
            .path("id")
            .asText();
    mvc.perform(get("/api/v1/team-chat/threads").header(HttpHeaders.AUTHORIZATION, bearer(finance)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[?(@.id=='" + groupId + "')].preview").value("notes.txt"));
    mvc.perform(
            patch("/api/v1/team-chat/messages/" + fileId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isOk());
    mvc.perform(
            patch("/api/v1/team-chat/messages/" + fileId)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());
    mvc.perform(
            get("/api/v1/team-chat/search")
                .param("q", "notes")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].snippet").value("notes.txt"));

    mvc.perform(
            get("/api/v1/team-chat/search")
                .param("q", "%%")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isBadRequest());
    mvc.perform(
            get("/api/v1/team-chat/threads/" + UUID.randomUUID() + "/messages")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isNotFound());
    mvc.perform(
            get("/api/v1/team-chat/messages/" + UUID.randomUUID() + "/file")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isNotFound());

    jdbc.update("update account set disabled = true where id = ?", UUID.fromString(pharmacistId));
    mvc.perform(
            post("/api/v1/team-chat/direct")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + pharmacistId + "\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/v1/team-chat/direct")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + UUID.randomUUID() + "\"}"))
        .andExpect(status().isBadRequest());
    String ownerPhone = phone();
    mvc.perform(json(post("/auth/otp/send"), otp(ownerPhone, "pharmacy", "signup")))
        .andExpect(status().isOk());
    verify(ownerPhone, "pharmacy", "signup");
    mvc.perform(
            post("/api/v1/team-chat/direct")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountId\":\"" + accountId(ownerPhone) + "\"}"))
        .andExpect(status().isBadRequest());

    jdbc.update(
        "delete from team_chat_member where thread_id = ? and account_id = ?",
        UUID.fromString(teamId),
        UUID.fromString(accountIdFromToken(admin)));
    mvc.perform(
            post("/api/v1/team-chat/threads/" + teamId + "/read")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk());

    for (int i = 0; i < 51; i++) {
      mvc.perform(
              multipart("/api/v1/team-chat/threads/" + teamId + "/messages")
                  .param("text", "capword " + i)
                  .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
          .andExpect(status().isOk());
    }
    mvc.perform(
            get("/api/v1/team-chat/search?q=capword")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(50));

    jdbc.update("delete from team_chat_thread where id = ?", UUID.fromString(teamId));
    try {
      mvc.perform(get("/api/v1/team-chat/threads").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
          .andExpect(status().isNotFound());
    } finally {
      jdbc.update(
          "insert into team_chat_thread (id, kind, created_at) values (?, 'team', now())",
          UUID.fromString(teamId));
    }
  }

  private String accountIdFromToken(String token) throws Exception {
    String payload = token.split("\\.")[1];
    String json = new String(java.util.Base64.getUrlDecoder().decode(payload));
    return this.json.readTree(json).path("sub").asText();
  }

  private String accountId(String national) {
    return jdbc.queryForObject(
            "select id from account where phone = ?", UUID.class, "+91" + national)
        .toString();
  }

  private String admin() throws Exception {
    String national = phone();
    TestAdmins.add(jdbc, national);
    jdbc.update("update account set display_name = 'Ada' where phone = ?", "+91" + national);
    return token(national, "admin", "login");
  }

  private String token(String national, String type, String purpose) throws Exception {
    mvc.perform(json(post("/auth/otp/send"), otp(national, type, purpose)))
        .andExpect(status().isOk());
    return verify(national, type, purpose).path("accessToken").asText();
  }

  private JsonNode verify(String national, String type, String purpose) throws Exception {
    String code = sms.lastCode("+91" + national, purpose);
    return body(
        mvc.perform(json(post("/auth/otp/verify"), verifyBody(national, type, purpose, code)))
            .andExpect(status().isOk())
            .andReturn());
  }

  private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
      org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
      String payload) {
    return request.contentType(MediaType.APPLICATION_JSON).content(payload);
  }

  private static String bearer(String token) {
    return "Bearer " + token;
  }

  private static String otp(String phone, String type, String purpose) {
    return "{\"phone\":\""
        + phone
        + "\",\"accountType\":\""
        + type
        + "\",\"purpose\":\""
        + purpose
        + "\"}";
  }

  private static String verifyBody(String phone, String type, String purpose, String code) {
    return "{\"phone\":\""
        + phone
        + "\",\"accountType\":\""
        + type
        + "\",\"purpose\":\""
        + purpose
        + "\",\"code\":\""
        + code
        + "\"}";
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private static String phone() {
    long value = Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L);
    return "9" + "%09d".formatted(value);
  }
}
