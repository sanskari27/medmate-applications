package in.medmate.clinic_server.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.JWTClaimsSet;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;

class IdentityRulesTest {

    private static final String SECRET = "it-jwt-secret-it-jwt-secret-it-32xx";
    private static final Instant NOW = Instant.parse("2026-06-01T00:00:00Z");

    @Test
    void parsesRolesAndEmailsAndPins() {
        assertThat(AccountType.parse(null)).isNull();
        assertThat(AccountType.parse(" ")).isNull();
        assertThat(AccountType.parse("nope")).isNull();
        assertThat(AccountType.parse("admin")).isEqualTo(AccountType.ADMIN);
        assertThat(UserRole.parse(" master ")).isEqualTo(UserRole.MASTER);
        assertThat(UserRole.parse("nope")).isNull();
        assertThat(UserRules.isMaster(AccountType.USER, UserRole.MASTER)).isTrue();
        assertThat(UserRules.isMaster(AccountType.ADMIN, null)).isFalse();
        assertThat(UserRules.isMaster(AccountType.USER, UserRole.NURSE)).isFalse();
        assertThat(UserRules.staffRole("reception")).isEqualTo(UserRole.RECEPTION);
        assertThat(UserRules.staffRole("master")).isNull();
        assertThat(UserRules.staffRole("owner")).isNull();
        assertThat(Emails.normalize(null)).isNull();
        assertThat(Emails.normalize("Ada@Example.com")).isEqualTo("ada@example.com");
        assertThat(Emails.normalize("not-an-email")).isNull();
        assertThat(Pins.valid("1234")).isTrue();
        assertThat(Pins.valid("123")).isFalse();
        assertThat(Pins.valid(null)).isFalse();
        assertThat(OtpPurpose.LOGIN.wire()).isEqualTo("login");
        assertThat(OtpPurpose.SIGNUP.wire()).isEqualTo("signup");
    }

    @Test
    void hashesAndRejectsAnUnknownDigest() {
        assertThat(Secrets.sha256("abc")).hasSize(64);
        assertThat(Secrets.otpCode()).hasSize(6);
        assertThat(Secrets.randomToken()).hasSize(64);
        assertThatThrownBy(() -> Secrets.digest("NOPE", new byte[] {1})).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void distinguishesAnExpiredAccessTokenFromARejectedOne() {
        AccessTokens tokens = new AccessTokens(SECRET, 180);
        UUID id = UUID.randomUUID();
        String token = tokens.issue(id, NOW);

        assertThat(tokens.read(token, NOW).status()).isEqualTo(AccessTokens.Status.VALID);
        assertThat(tokens.read(token, NOW).accountId()).isEqualTo(id);
        assertThat(tokens.read(token, NOW.plusSeconds(180)).status()).isEqualTo(AccessTokens.Status.EXPIRED);
        assertThat(tokens.read("not-a-token", NOW).status()).isEqualTo(AccessTokens.Status.REJECTED);
        AccessTokens other = new AccessTokens("another-secret-another-secret-32b", 180);
        assertThat(tokens.read(other.issue(id, NOW), NOW).status()).isEqualTo(AccessTokens.Status.REJECTED);
        assertThatThrownBy(() -> new AccessTokens("short", 180)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> AccessTokens.sign(
                        new JWTClaimsSet.Builder().subject(id.toString()).build(),
                        SECRET.getBytes(StandardCharsets.UTF_8),
                        JWSAlgorithm.RS256))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void requiresAnAccountPrincipal() {
        AccountPrincipal principal = new AccountPrincipal(
                UUID.randomUUID(),
                AccountType.USER,
                UserRole.MASTER,
                "+919876543210",
                "ada@example.com",
                "Ada",
                UUID.randomUUID(),
                false,
                false);
        Authentication authentication = new AccountAuthentication(principal);

        assertThat(Current.require(authentication)).isEqualTo(principal);
        assertThat(authentication.getPrincipal()).isEqualTo(principal);
        assertThat(authentication.getCredentials()).isEqualTo("");
        assertThatThrownBy(() -> Current.require(null))
                .isInstanceOf(in.medmate.clinic_server.shared.ApiProblem.class)
                .extracting("status")
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        Authentication other = org.mockito.Mockito.mock(Authentication.class);
        org.mockito.Mockito.when(other.getPrincipal()).thenReturn("other");
        assertThatThrownBy(() -> Current.require(other)).isInstanceOf(in.medmate.clinic_server.shared.ApiProblem.class);
    }

    @Test
    void recordsALocalOtpAndADeployedOtp() {
        RecordingSmsSender local = sender("local");
        local.send("+919876543210", "123456", OtpPurpose.LOGIN);
        assertThat(local.latestCode("+919876543210")).isEqualTo("123456");
        assertThat(local.latestCode("+910000000000")).isNull();
        assertThat(local.messages()).hasSize(1);

        RecordingSmsSender deployed = sender("it");
        deployed.send("+919876543210", "654321", OtpPurpose.SIGNUP);
        assertThat(deployed.latestCode("+919876543210")).isEqualTo("654321");
    }

    @Test
    void choosesTelinfyOnlyWhenTheApiKeyIsSet() {
        RecordingSmsSender recording = sender("it");
        IdentityConfiguration configuration = new IdentityConfiguration();

        assertThat(configuration.smsSender(properties(null), recording)).isSameAs(recording);
        assertThat(configuration.smsSender(properties(new MedmateIdentityProperties.Sms(null)), recording))
                .isSameAs(recording);
        assertThat(configuration.smsSender(properties(new MedmateIdentityProperties.Sms(" ")), recording))
                .isSameAs(recording);
        assertThat(configuration.smsSender(properties(new MedmateIdentityProperties.Sms("key")), recording))
                .isInstanceOf(TelinfySmsSender.class);
    }

    private static RecordingSmsSender sender(String profile) {
        Environment environment = org.mockito.Mockito.mock(Environment.class);
        org.mockito.Mockito.when(environment.getActiveProfiles()).thenReturn(new String[] {profile});
        return new RecordingSmsSender(environment);
    }

    private static MedmateIdentityProperties properties(MedmateIdentityProperties.Sms sms) {
        return new MedmateIdentityProperties(new MedmateIdentityProperties.Jwt(SECRET, 180, 1800), sms);
    }
}
