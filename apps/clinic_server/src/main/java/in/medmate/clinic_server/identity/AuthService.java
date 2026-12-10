package in.medmate.clinic_server.identity;

import in.medmate.clinic_server.shared.ApiProblem;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod"})
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final IdentityStore accounts;
    private final AccountDirectory directory;
    private final AccountCreator creator;
    private final SessionIssuer sessions;
    private final SmsSender sms;
    private final PasswordEncoder pins;
    private final MedmateIdentityProperties properties;
    private final Clock clock;

    public AuthService(
            IdentityStore accounts,
            AccountDirectory directory,
            AccountCreator creator,
            SessionIssuer sessions,
            SmsSender sms,
            PasswordEncoder pins,
            MedmateIdentityProperties properties,
            Clock clock) {
        this.accounts = accounts;
        this.directory = directory;
        this.creator = creator;
        this.sessions = sessions;
        this.sms = sms;
        this.pins = pins;
        this.properties = properties;
        this.clock = clock;
    }

    public OtpSendResponse send(String rawPhone, String rawType, String rawPurpose) {
        String phone = phone(rawPhone);
        AccountType type = type(rawType);
        OtpPurpose purpose = purpose(rawPurpose);
        if (purpose == OtpPurpose.SIGNUP && type != AccountType.CLINIC) {
            throw bad("Signup is only for a clinic owner");
        }
        if (purpose == OtpPurpose.PIN_RESET && type != AccountType.CLINIC) {
            throw bad("PIN reset is only for a clinic owner");
        }
        IdentityStore.AccountRow existing = accounts.findAccount(phone, type).orElse(null);
        if (purpose == OtpPurpose.SIGNUP && existing != null) {
            throw conflict("A clinic account already exists for this phone");
        }
        if (purpose == OtpPurpose.LOGIN && pinLogin(existing)) {
            return new OtpSendResponse("pin");
        }
        if (purpose == OtpPurpose.PIN_RESET && !pinResetAllowed(existing)) {
            throw bad("PIN reset is not available");
        }
        if (!shouldDeliver(purpose, existing)) {
            return new OtpSendResponse("otp");
        }
        String code = Secrets.otpCode();
        Instant now = clock.instant();
        accounts.upsertOtp(phone, type, purpose, OtpMachine.issue(Secrets.sha256(code), now));
        try {
            sms.send(phone, code, purpose);
        } catch (RuntimeException exception) {
            accounts.deleteOtp(phone, type, purpose);
            log.warn("OTP delivery failed for {}", phone);
            throw new ApiProblem(HttpStatus.SERVICE_UNAVAILABLE, "OTP unavailable", "OTP could not be sent");
        }
        return new OtpSendResponse("otp");
    }

    @Transactional
    public SessionIssuer.SessionResponse verify(String rawPhone, String rawType, String rawPurpose, String code) {
        String phone = phone(rawPhone);
        AccountType type = type(rawType);
        OtpPurpose purpose = purpose(rawPurpose);
        if (code == null || code.isBlank()) {
            throw unauthorized("Code was not accepted");
        }
        IdentityStore.OtpRow challenge = accounts.findOtp(phone, type, purpose).orElse(null);
        if (challenge == null) {
            throw unauthorized("Code was not accepted");
        }
        OtpMachine.Verdict verdict = OtpMachine.judge(
                new OtpMachine.State(challenge.codeHash(), challenge.expiresAt(), challenge.attempts()),
                Secrets.sha256(code.trim()),
                clock.instant());
        switch (verdict) {
            case TOO_MANY -> throw unauthorized("Request a new code");
            case EXPIRED -> throw unauthorized("Code has expired");
            case MISMATCH -> {
                accounts.incrementOtpAttempts(phone, type, purpose);
                throw unauthorized("Code was not accepted");
            }
            case OK -> accounts.deleteOtp(phone, type, purpose);
        }
        IdentityStore.AccountRow account = resolve(phone, type, purpose);
        AccountPrincipal principal = directory.load(account);
        if (principal.disabled()) {
            throw unauthorized("Code was not accepted");
        }
        if (purpose == OtpPurpose.PIN_RESET && !pinResetAllowed(account)) {
            throw unauthorized("Code was not accepted");
        }
        return sessions.issue(principal, clock.instant());
    }

    public SessionIssuer.SessionResponse pin(String rawPhone, String rawType, String pin) {
        if (!Pins.valid(pin)) {
            throw bad("PIN must be 4 digits");
        }
        String phone = phone(rawPhone);
        AccountType type = type(rawType);
        IdentityStore.AccountRow account = accounts.findAccount(phone, type).orElse(null);
        if (!pinLogin(account)) {
            throw unauthorized("PIN was not accepted");
        }
        String hash = accounts.pinHash(account.id()).orElse("");
        if (!pins.matches(pin, hash)) {
            throw unauthorized("PIN was not accepted");
        }
        return sessions.issue(directory.load(account), clock.instant());
    }

    public SessionIssuer.AccountResponse setPin(AccountPrincipal principal, String pin) {
        if (!Pins.valid(pin)) {
            throw bad("PIN must be 4 digits");
        }
        if (!ClinicAccess.canSetPin(
                principal.accountType(),
                principal.clinicRole(),
                principal.verificationStatus(),
                principal.disabled())) {
            throw forbidden("PIN can be set by the clinic owner");
        }
        accounts.savePin(principal.id(), pins.encode(pin), clock.instant());
        return SessionIssuer.AccountResponse.from(directory.load(principal.id()));
    }

    @Transactional
    public SessionIssuer.SessionResponse refresh(String refreshToken) {
        IdentityStore.RefreshRow row = refreshRow(refreshToken);
        accounts.revokeRefresh(Secrets.sha256(refreshToken));
        AccountPrincipal principal = directory.load(row.accountId());
        if (principal == null || principal.disabled()) {
            throw unauthorized("Session was not accepted");
        }
        return sessions.issue(principal, clock.instant());
    }

    public void signOut(String refreshToken) {
        refreshRow(refreshToken);
        accounts.revokeRefresh(Secrets.sha256(refreshToken));
    }

    public BootstrapResponse bootstrap(String presented, String rawPhone) {
        String expected = properties.adminBootstrapToken() == null ? "" : properties.adminBootstrapToken();
        String given = presented == null ? "" : presented;
        if (expected.isBlank() || !Secrets.equal(expected, given)) {
            throw unauthorized("Sign in is required");
        }
        String phone = phone(rawPhone);
        IdentityStore.AccountRow existing =
                accounts.findAccount(phone, AccountType.ADMIN).orElse(null);
        if (existing != null) {
            return new BootstrapResponse(existing.id(), false);
        }
        try {
            IdentityStore.AccountRow created = creator.create(phone, AccountType.ADMIN, clock.instant());
            return new BootstrapResponse(created.id(), true);
        } catch (DuplicateKeyException exception) {
            IdentityStore.AccountRow winner =
                    accounts.findAccount(phone, AccountType.ADMIN).orElse(null);
            if (winner != null) {
                return new BootstrapResponse(winner.id(), false);
            }
            throw conflict("An account already exists for this phone");
        }
    }

    private IdentityStore.AccountRow resolve(String phone, AccountType type, OtpPurpose purpose) {
        IdentityStore.AccountRow existing = accounts.findAccount(phone, type).orElse(null);
        if (purpose == OtpPurpose.SIGNUP) {
            if (existing != null) {
                throw conflict("A clinic account already exists for this phone");
            }
            try {
                return creator.createOwner(phone, clock.instant());
            } catch (DuplicateKeyException exception) {
                throw conflict("A clinic account already exists for this phone");
            }
        }
        if (existing != null) {
            return existing;
        }
        throw unauthorized("Code was not accepted");
    }

    private boolean pinLogin(IdentityStore.AccountRow account) {
        if (account == null) {
            return false;
        }
        AccountPrincipal principal = directory.load(account);
        return ClinicAccess.pinLogin(
                principal.accountType(),
                principal.clinicRole(),
                principal.verificationStatus(),
                principal.pinSet(),
                principal.disabled());
    }

    private boolean pinResetAllowed(IdentityStore.AccountRow account) {
        if (account == null) {
            return false;
        }
        AccountPrincipal principal = directory.load(account);
        return ClinicAccess.pinResetAllowed(
                principal.accountType(),
                principal.clinicRole(),
                principal.verificationStatus(),
                principal.pinSet(),
                principal.disabled());
    }

    private boolean shouldDeliver(OtpPurpose purpose, IdentityStore.AccountRow existing) {
        if (purpose == OtpPurpose.SIGNUP || purpose == OtpPurpose.PIN_RESET) {
            return true;
        }
        return existing != null && !existing.disabled();
    }

    private IdentityStore.RefreshRow refreshRow(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw unauthorized("Session was not accepted");
        }
        IdentityStore.RefreshRow row =
                accounts.findRefresh(Secrets.sha256(refreshToken)).orElse(null);
        if (row == null || row.revoked() || !clock.instant().isBefore(row.expiresAt())) {
            throw unauthorized("Session was not accepted");
        }
        return row;
    }

    private static String phone(String raw) {
        String phone = PhoneNumbers.normalize(raw);
        if (phone == null) {
            throw bad("Enter an Indian mobile number");
        }
        return phone;
    }

    private static AccountType type(String raw) {
        AccountType type = AccountType.parse(raw);
        if (type == null) {
            throw bad("Account type is required");
        }
        return type;
    }

    private static OtpPurpose purpose(String raw) {
        OtpPurpose purpose = OtpPurpose.parse(raw);
        if (purpose == null) {
            throw bad("Purpose is required");
        }
        return purpose;
    }

    private static ApiProblem bad(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", detail);
    }

    private static ApiProblem unauthorized(String detail) {
        return new ApiProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", detail);
    }

    private static ApiProblem forbidden(String detail) {
        return new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", detail);
    }

    private static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }

    public record OtpSendResponse(String mode) {}

    public record BootstrapResponse(UUID accountId, boolean created) {}
}
