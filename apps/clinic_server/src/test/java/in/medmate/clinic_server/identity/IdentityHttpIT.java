package in.medmate.clinic_server.identity;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Import(IdentityHttpIT.Clocks.class)
class IdentityHttpIT {

    static final Instant START = Instant.parse("2026-06-01T00:00:00Z");

    private static final AtomicInteger SEQUENCE =
            new AtomicInteger(100_000_000 + (int) Math.floorMod(System.nanoTime(), 800_000_000L));

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private SmsSender sms;

    private final java.util.Map<String, String> codes = new java.util.HashMap<>();

    @BeforeEach
    void setUp() {
        clock.set(START);
        codes.clear();
        reset(sms);
        doAnswer(invocation -> {
                    codes.put(invocation.getArgument(0), invocation.getArgument(1));
                    return null;
                })
                .when(sms)
                .send(anyString(), anyString(), any());
    }

    @Test
    void registersAMasterAndRejectsDuplicates() throws Exception {
        String phone = phone();
        String email = email();
        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("Ada Lovelace", email, "12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("phone_invalid"));

        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("Ada Lovelace", "not-an-email", phone)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fields[0].name").value("email"));

        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("x".repeat(121), email, phone)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fields[0].name").value("displayName"));

        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Ada\",\"email\":\"" + email + "\",\"phone\":\"" + phone
                                + "\",\"extra\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("Ada Lovelace", email.toUpperCase(), phone)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purpose").value("signup"))
                .andExpect(jsonPath("$.expiresIn").value(600))
                .andExpect(jsonPath("$.pinConfigured").value(false))
                .andExpect(jsonPath("$.phone").value("+91" + phone));

        mvc.perform(post("/auth/signup/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(phone, "12")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mvc.perform(post("/auth/signup/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(phone, "000000")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("otp_not_accepted"));

        JsonNode session = verify(phone, "signup");
        assertSession(session);
        org.assertj.core.api.Assertions.assertThat(
                        session.path("account").path("role").asText())
                .isEqualTo("master");
        org.assertj.core.api.Assertions.assertThat(
                        session.path("account").path("masterId").asText())
                .isEqualTo(session.path("account").path("id").asText());
        org.assertj.core.api.Assertions.assertThat(
                        session.path("account").path("email").asText())
                .isEqualTo(email);

        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("Ada", email(), phone)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("phone_taken"));
        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("Ada", email, phone())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("email_taken"));
    }

    @Test
    void rejectsACodeThatIsExpiredOrTriedTooOften() throws Exception {
        String phone = phone();
        sendSignup(phone, email(), "Ada");
        clock.advance(Duration.ofMinutes(10));
        mvc.perform(post("/auth/signup/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(phone, codes.get("+91" + phone))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("otp_expired"));

        clock.set(START);
        String locked = phone();
        sendSignup(locked, email(), "Ada");
        for (int attempt = 0; attempt < 5; attempt++) {
            mvc.perform(post("/auth/signup/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(codeBody(locked, "000000")))
                    .andExpect(jsonPath("$.code").value("otp_not_accepted"));
        }
        mvc.perform(post("/auth/signup/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(locked, codes.get("+91" + locked))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("otp_too_many_attempts"));
    }

    @Test
    void logsInByOtpAndByPin() throws Exception {
        String phone = phone();
        JsonNode session = register(phone, email(), "Ada");
        String token = session.path("accessToken").asText();

        mvc.perform(post("/auth/login/pin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"pin\":\"1234\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("pin_not_configured"));

        mvc.perform(post("/auth/pin")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pin\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mvc.perform(post("/auth/pin")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pin\":\"1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pinConfigured").value(true))
                .andExpect(jsonPath("$.role").value("master"));

        mvc.perform(post("/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purpose").value("login"))
                .andExpect(jsonPath("$.pinConfigured").value(true));
        JsonNode otpSession = verify(phone, "login");
        assertSession(otpSession);

        mvc.perform(post("/auth/login/pin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"pin\":\"0000\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("pin_not_accepted"));

        mvc.perform(post("/auth/login/pin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"pin\":\"1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.account.pinConfigured").value(true));

        mvc.perform(post("/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"9000000000\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account_not_found"));

        mvc.perform(post("/auth/login/pin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"9000000000\",\"pin\":\"1234\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account_not_found"));
    }

    @Test
    void refreshesUntilTheRefreshTokenExpiresOrIsRevoked() throws Exception {
        JsonNode session = register(phone(), email(), "Ada");
        String refresh = session.path("refreshToken").asText();
        String access = session.path("accessToken").asText();

        clock.advance(Duration.ofSeconds(181));
        mvc.perform(post("/auth/pin")
                        .header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pin\":\"1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("access_token_expired"))
                .andExpect(jsonPath("$.requestId").isString());

        mvc.perform(post("/auth/login/otp")
                        .header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\""
                                + session.path("account").path("phone").asText() + "\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/auth/pin")
                        .header("Authorization", "Bearer not-a-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pin\":\"1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));

        mvc.perform(post("/auth/pin")
                        .header("Authorization", "Bearer ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pin\":\"1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Sign in is required."));

        mvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody("Bo", email(), phone(), "reception")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));

        JsonNode rotated = read(mvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresIn").value(180))
                .andExpect(jsonPath("$.refreshExpiresIn").value(1800))
                .andReturn());
        mvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("refresh_token_rejected"));

        String next = rotated.path("refreshToken").asText();
        mvc.perform(post("/auth/sign-out")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + next + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revoked").value(true))
                .andExpect(jsonPath("$.accountId")
                        .value(session.path("account").path("id").asText()));
        mvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + next + "\"}"))
                .andExpect(jsonPath("$.code").value("refresh_token_rejected"));

        JsonNode fresh = register(phone(), email(), "Bea");
        clock.advance(Duration.ofSeconds(1801));
        mvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\""
                                + fresh.path("refreshToken").asText() + "\"}"))
                .andExpect(jsonPath("$.code").value("refresh_token_rejected"));
        mvc.perform(post("/auth/sign-out")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"missing-token\"}"))
                .andExpect(jsonPath("$.code").value("refresh_token_rejected"));
    }

    @Test
    void letsAMasterCreateStaffAndKeepsTenantsApart() throws Exception {
        JsonNode master = register(phone(), email(), "Master");
        String token = master.path("accessToken").asText();
        String masterId = master.path("account").path("id").asText();
        for (String role : java.util.List.of("admin", "reception", "nurse", "lab", "accounts")) {
            mvc.perform(post("/users")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(userBody("Staff", email(), phone(), role)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.role").value(role))
                    .andExpect(jsonPath("$.masterId").value(masterId))
                    .andExpect(jsonPath("$.accountType").value("user"))
                    .andExpect(jsonPath("$.pinConfigured").value(false));
        }
        mvc.perform(post("/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody("Staff", email(), phone(), "master")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("role_not_allowed"));
        mvc.perform(post("/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody("Staff", email(), "12345", "nurse")))
                .andExpect(jsonPath("$.code").value("phone_invalid"));
        mvc.perform(post("/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody("Staff", "not-an-email", phone(), "nurse")))
                .andExpect(jsonPath("$.code").value("validation_failed"));
        mvc.perform(post("/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody("x".repeat(121), email(), phone(), "nurse")))
                .andExpect(jsonPath("$.code").value("validation_failed"));
        mvc.perform(post("/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody(
                                "Staff",
                                email(),
                                master.path("account").path("phone").asText(),
                                "nurse")))
                .andExpect(jsonPath("$.code").value("phone_taken"));
        mvc.perform(post("/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody(
                                "Staff", master.path("account").path("email").asText(), phone(), "nurse")))
                .andExpect(jsonPath("$.code").value("email_taken"));

        String staffPhone = phone();
        mvc.perform(post("/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody("Nurse", email(), staffPhone, "nurse")))
                .andExpect(status().isCreated());
        login(staffPhone);
        String staffToken = verify(staffPhone, "login").path("accessToken").asText();
        mvc.perform(post("/users")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody("Other", email(), phone(), "lab")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));

        JsonNode other = register(phone(), email(), "Other master");
        String created = read(mvc.perform(post("/users")
                                .header(
                                        "Authorization",
                                        "Bearer " + other.path("accessToken").asText())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(userBody("Reception", email(), phone(), "reception")))
                        .andExpect(status().isCreated())
                        .andReturn())
                .path("masterId")
                .asText();
        org.assertj.core.api.Assertions.assertThat(created)
                .isEqualTo(other.path("account").path("id").asText())
                .isNotEqualTo(masterId);
    }

    @Test
    void letsAHandInsertedAdminSignInAndNotCreateUsers() throws Exception {
        String phone = phone();
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO account (id, phone, email, display_name, account_type, role, master_id, disabled, created_at)
                VALUES (?, ?, ?, 'Platform', 'admin', NULL, NULL, FALSE, ?)
                """,
                id,
                "+91" + phone,
                email(),
                Timestamp.from(START));
        login(phone);
        JsonNode session = verify(phone, "login");
        org.assertj.core.api.Assertions.assertThat(
                        session.path("account").path("accountType").asText())
                .isEqualTo("admin");
        org.assertj.core.api.Assertions.assertThat(
                        session.path("account").path("role").isNull())
                .isTrue();
        org.assertj.core.api.Assertions.assertThat(
                        session.path("account").path("masterId").isNull())
                .isTrue();
        mvc.perform(post("/users")
                        .header(
                                "Authorization",
                                "Bearer " + session.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userBody("Staff", email(), phone(), "nurse")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
    }

    @Test
    void reportsADisabledAccountAndAFailedDelivery() throws Exception {
        String phone = phone();
        JsonNode session = register(phone, email(), "Ada");
        jdbc.update(
                "UPDATE account SET disabled = TRUE WHERE id = ?",
                UUID.fromString(session.path("account").path("id").asText()));
        mvc.perform(post("/auth/login/otp")
                        .header(
                                "Authorization",
                                "Bearer " + session.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));
        mvc.perform(post("/auth/login/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(phone, "123456")))
                .andExpect(jsonPath("$.code").value("otp_not_accepted"));
        mvc.perform(post("/auth/login/pin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\",\"pin\":\"1234\"}"))
                .andExpect(jsonPath("$.code").value("unauthorized"));
        mvc.perform(post("/auth/pin")
                        .header(
                                "Authorization",
                                "Bearer " + session.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pin\":\"1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));
        mvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\""
                                + session.path("refreshToken").asText() + "\"}"))
                .andExpect(jsonPath("$.code").value("refresh_token_rejected"));

        reset(sms);
        doThrow(new IllegalStateException("down")).when(sms).send(anyString(), anyString(), any());
        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("Ada", email(), phone())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("otp_unavailable"));
    }

    @Test
    void rejectsSignupVerificationWhenThePendingAccountIsNoLongerFree() throws Exception {
        String phone = phone();
        String email = email();
        sendSignup(phone, email, "Ada");
        UUID taken = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO account (id, phone, email, display_name, account_type, role, master_id, created_at)
                VALUES (?, ?, ?, 'Taken', 'user', 'master', ?, ?)
                """,
                taken,
                "+91" + phone,
                "taken-" + email,
                taken,
                Timestamp.from(START));
        mvc.perform(post("/auth/signup/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(phone, codes.get("+91" + phone))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("phone_taken"));

        String emailPhone = phone();
        String shared = email();
        sendSignup(emailPhone, shared, "Bea");
        register(phone(), shared, "Owner");
        mvc.perform(post("/auth/signup/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(emailPhone, codes.get("+91" + emailPhone))))
                .andExpect(jsonPath("$.code").value("email_taken"));

        String bare = phone();
        jdbc.update(
                """
                INSERT INTO otp_challenge (phone, purpose, code_hash, display_name, email, expires_at, attempts)
                VALUES (?, 'signup', ?, NULL, NULL, ?, 0)
                """,
                "+91" + bare,
                Secrets.sha256("123456"),
                Timestamp.from(START.plus(Duration.ofMinutes(10))));
        mvc.perform(post("/auth/signup/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(bare, "123456")))
                .andExpect(jsonPath("$.code").value("otp_not_accepted"));
        mvc.perform(post("/auth/signup/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(phone(), "123456")))
                .andExpect(jsonPath("$.code").value("otp_not_accepted"));

        String orphan = phone();
        jdbc.update(
                """
                INSERT INTO otp_challenge (phone, purpose, code_hash, display_name, email, expires_at, attempts)
                VALUES (?, 'login', ?, NULL, NULL, ?, 0)
                """,
                "+91" + orphan,
                Secrets.sha256("654321"),
                Timestamp.from(START.plus(Duration.ofMinutes(10))));
        mvc.perform(post("/auth/login/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(orphan, "654321")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("account_not_found"));
    }

    @Test
    void rejectsATokenForADeletedAccount() throws Exception {
        JsonNode session = register(phone(), email(), "Ada");
        UUID id = UUID.fromString(session.path("account").path("id").asText());
        jdbc.update("DELETE FROM refresh_session WHERE account_id = ?", id);
        jdbc.update(
                "DELETE FROM otp_challenge WHERE phone = ?",
                session.path("account").path("phone").asText());
        jdbc.update("DELETE FROM account WHERE id = ?", id);
        mvc.perform(post("/auth/pin")
                        .header(
                                "Authorization",
                                "Bearer " + session.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pin\":\"1234\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthorized"));
    }

    private JsonNode register(String phone, String email, String name) throws Exception {
        sendSignup(phone, email, name);
        return verify(phone, "signup");
    }

    private void sendSignup(String phone, String email, String name) throws Exception {
        mvc.perform(post("/auth/signup/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody(name, email, phone)))
                .andExpect(status().isOk());
    }

    private void login(String phone) throws Exception {
        mvc.perform(post("/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk());
    }

    private JsonNode verify(String phone, String path) throws Exception {
        return read(mvc.perform(post("/auth/" + path + "/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(codeBody(phone, codes.get("+91" + phone))))
                .andExpect(status().isOk())
                .andReturn());
    }

    private JsonNode read(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    private static void assertSession(JsonNode session) {
        org.assertj.core.api.Assertions.assertThat(session.path("accessToken").asText())
                .isNotBlank();
        org.assertj.core.api.Assertions.assertThat(session.path("refreshToken").asText())
                .isNotBlank();
        org.assertj.core.api.Assertions.assertThat(session.path("tokenType").asText())
                .isEqualTo("Bearer");
        org.assertj.core.api.Assertions.assertThat(session.path("expiresIn").asInt())
                .isEqualTo(180);
        org.assertj.core.api.Assertions.assertThat(
                        session.path("refreshExpiresIn").asInt())
                .isEqualTo(1800);
    }

    private static String signupBody(String name, String email, String phone) {
        return "{\"displayName\":\"" + name + "\",\"email\":\"" + email + "\",\"phone\":\"" + phone + "\"}";
    }

    private static String codeBody(String phone, String code) {
        return "{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}";
    }

    private static String userBody(String name, String email, String phone, String role) {
        return "{\"displayName\":\"" + name + "\",\"email\":\"" + email + "\",\"phone\":\"" + phone + "\",\"role\":\""
                + role + "\"}";
    }

    private static String phone() {
        return "9%09d".formatted(SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "person" + SEQUENCE.incrementAndGet() + "@example.com";
    }

    static final class MutableClock extends java.time.Clock {
        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void set(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public java.time.Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    @TestConfiguration
    static class Clocks {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock(START);
        }
    }
}
