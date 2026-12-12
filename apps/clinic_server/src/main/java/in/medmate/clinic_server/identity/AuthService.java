package in.medmate.clinic_server.identity;

import in.medmate.clinic_server.shared.ApiProblem;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "it"})
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final IdentityStore accounts;
    private final OtpAttempts attempts;
    private final SessionIssuer sessions;
    private final SmsSender sms;
    private final PasswordEncoder pins;
    private final java.time.Clock clock;

    public AuthService(
            IdentityStore accounts,
            OtpAttempts attempts,
            SessionIssuer sessions,
            SmsSender sms,
            PasswordEncoder pins,
            java.time.Clock clock) {
        this.accounts = accounts;
        this.attempts = attempts;
        this.sessions = sessions;
        this.sms = sms;
        this.pins = pins;
        this.clock = clock;
    }

    public IdentityResponses.Otp sendSignup(String displayName, String email, String phone) {
        String name = name(displayName);
        String address = email(email);
        String mobile = phone(phone);
        if (accounts.findByPhone(mobile).isPresent()) {
            throw problem(HttpStatus.CONFLICT, "Conflict", "phone_taken", "An account already uses this phone number.");
        }
        if (accounts.findByEmail(address).isPresent()) {
            throw problem(HttpStatus.CONFLICT, "Conflict", "email_taken", "An account already uses this email.");
        }
        deliver(mobile, OtpPurpose.SIGNUP, name, address);
        return new IdentityResponses.Otp(mobile, OtpPurpose.SIGNUP.wire(), OtpMachine.TTL.toSeconds(), false);
    }

    @Transactional
    public IdentityResponses.Session verifySignup(String rawPhone, String rawCode) {
        String mobile = phone(rawPhone);
        IdentityStore.OtpRow challenge = accept(mobile, OtpPurpose.SIGNUP, rawCode);
        if (challenge.displayName() == null || challenge.email() == null) {
            throw problem(
                    HttpStatus.UNAUTHORIZED,
                    "Unauthorized",
                    "otp_not_accepted",
                    "Request a new signup code. This one is missing a name or email.");
        }
        if (accounts.findByPhone(mobile).isPresent()) {
            throw problem(HttpStatus.CONFLICT, "Conflict", "phone_taken", "An account already uses this phone number.");
        }
        if (accounts.findByEmail(challenge.email()).isPresent()) {
            throw problem(HttpStatus.CONFLICT, "Conflict", "email_taken", "An account already uses this email.");
        }
        UUID id = UUID.randomUUID();
        accounts.insertAccount(
                id,
                mobile,
                challenge.email(),
                challenge.displayName(),
                AccountType.USER,
                UserRole.MASTER,
                id,
                clock.instant());
        return sessions.issue(accounts.findById(id).orElseThrow());
    }

    public IdentityResponses.Otp sendLogin(String rawPhone) {
        String mobile = phone(rawPhone);
        AccountPrincipal account = accounts.findByPhone(mobile)
                .orElseThrow(() -> problem(
                        HttpStatus.NOT_FOUND, "Not found", "account_not_found", "No account uses this phone number."));
        if (account.disabled()) {
            throw problem(HttpStatus.UNAUTHORIZED, "Unauthorized", "unauthorized", "This account is disabled.");
        }
        deliver(mobile, OtpPurpose.LOGIN, null, null);
        return new IdentityResponses.Otp(
                mobile, OtpPurpose.LOGIN.wire(), OtpMachine.TTL.toSeconds(), account.pinConfigured());
    }

    @Transactional
    public IdentityResponses.Session verifyLogin(String rawPhone, String rawCode) {
        String mobile = phone(rawPhone);
        accept(mobile, OtpPurpose.LOGIN, rawCode);
        return sessions.issue(requireActive(mobile));
    }

    public IdentityResponses.Session loginPin(String rawPhone, String pin) {
        String mobile = phone(rawPhone);
        requirePin(pin);
        AccountPrincipal account = requireActive(mobile);
        String hash = accounts.findPinHash(account.id())
                .orElseThrow(() ->
                        problem(HttpStatus.CONFLICT, "Conflict", "pin_not_configured", "This account has no PIN."));
        if (!pins.matches(pin, hash)) {
            throw problem(HttpStatus.UNAUTHORIZED, "Unauthorized", "pin_not_accepted", "That PIN does not match.");
        }
        return sessions.issue(account);
    }

    @Transactional
    public IdentityResponses.Account setPin(AccountPrincipal current, String pin) {
        requirePin(pin);
        accounts.upsertPin(current.id(), pins.encode(pin), clock.instant());
        return IdentityResponses.Account.from(accounts.findById(current.id()).orElseThrow());
    }

    @Transactional
    public IdentityResponses.Session refresh(String refreshToken) {
        IdentityStore.RefreshRow row = liveRefresh(refreshToken);
        AccountPrincipal account = accounts.findById(row.accountId())
                .filter(found -> !found.disabled())
                .orElseThrow(() -> problem(
                        HttpStatus.UNAUTHORIZED,
                        "Unauthorized",
                        "refresh_token_rejected",
                        "Sign in again. This session is no longer valid."));
        accounts.revokeRefresh(Secrets.sha256(refreshToken.trim()));
        return sessions.issue(account);
    }

    @Transactional
    public IdentityResponses.SignOut signOut(String refreshToken) {
        IdentityStore.RefreshRow row = liveRefresh(refreshToken);
        accounts.revokeRefresh(Secrets.sha256(refreshToken.trim()));
        return new IdentityResponses.SignOut(row.accountId(), true);
    }

    private IdentityStore.RefreshRow liveRefresh(String refreshToken) {
        IdentityStore.RefreshRow row =
                accounts.findRefresh(Secrets.sha256(refreshToken.trim())).orElse(null);
        if (row == null || row.revoked() || !row.expiresAt().isAfter(clock.instant())) {
            throw problem(
                    HttpStatus.UNAUTHORIZED,
                    "Unauthorized",
                    "refresh_token_rejected",
                    "Sign in again. This session is no longer valid.");
        }
        return row;
    }

    private void deliver(String phone, OtpPurpose purpose, String displayName, String email) {
        String code = Secrets.otpCode();
        accounts.upsertOtp(
                phone,
                purpose,
                Secrets.sha256(code),
                displayName,
                email,
                OtpMachine.issue(Secrets.sha256(code), clock.instant()));
        try {
            sms.send(phone, code, purpose);
        } catch (RuntimeException exception) {
            accounts.deleteOtp(phone, purpose);
            log.warn("OTP delivery failed");
            throw problem(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Service unavailable",
                    "otp_unavailable",
                    "The text could not be sent. Try again.");
        }
    }

    private IdentityStore.OtpRow accept(String phone, OtpPurpose purpose, String rawCode) {
        requireCode(rawCode);
        IdentityStore.OtpRow challenge = accounts.findOtp(phone, purpose)
                .orElseThrow(() -> problem(
                        HttpStatus.UNAUTHORIZED,
                        "Unauthorized",
                        "otp_not_accepted",
                        "No code is waiting for this number. Request a new one."));
        OtpMachine.Verdict verdict = OtpMachine.judge(
                new OtpMachine.State(challenge.codeHash(), challenge.expiresAt(), challenge.attempts()),
                Secrets.sha256(rawCode.trim()),
                clock.instant());
        return switch (verdict) {
            case TOO_MANY -> throw problem(
                    HttpStatus.UNAUTHORIZED,
                    "Unauthorized",
                    "otp_too_many_attempts",
                    "Too many wrong attempts. Request a new code.");
            case EXPIRED -> throw problem(
                    HttpStatus.UNAUTHORIZED, "Unauthorized", "otp_expired", "The code has expired. Request a new one.");
            case MISMATCH -> {
                attempts.increment(phone, purpose);
                throw problem(
                        HttpStatus.UNAUTHORIZED,
                        "Unauthorized",
                        "otp_not_accepted",
                        "That code does not match. Try again.");
            }
            case OK -> {
                accounts.deleteOtp(phone, purpose);
                yield challenge;
            }
        };
    }

    private AccountPrincipal requireActive(String phone) {
        AccountPrincipal account = accounts.findByPhone(phone)
                .orElseThrow(() -> problem(
                        HttpStatus.NOT_FOUND, "Not found", "account_not_found", "No account uses this phone number."));
        if (account.disabled()) {
            throw problem(HttpStatus.UNAUTHORIZED, "Unauthorized", "unauthorized", "This account is disabled.");
        }
        return account;
    }

    private static void requirePin(String pin) {
        if (!Pins.valid(pin)) {
            throw problem(
                    HttpStatus.BAD_REQUEST,
                    "Bad request",
                    "validation_failed",
                    "Enter a 4-digit PIN.",
                    new ApiProblem.Field("pin", "Enter a 4-digit PIN."));
        }
    }

    private static void requireCode(String code) {
        if (code == null || !code.trim().matches("^[0-9]{6}$")) {
            throw problem(
                    HttpStatus.BAD_REQUEST,
                    "Bad request",
                    "validation_failed",
                    "Enter the 6-digit code.",
                    new ApiProblem.Field("code", "Enter the 6-digit code."));
        }
    }

    private static String phone(String raw) {
        String mobile = PhoneNumbers.normalize(raw);
        if (mobile == null) {
            throw problem(HttpStatus.BAD_REQUEST, "Bad request", "phone_invalid", "Enter an Indian mobile number.");
        }
        return mobile;
    }

    private static String email(String raw) {
        String address = Emails.normalize(raw);
        if (address == null) {
            throw problem(
                    HttpStatus.BAD_REQUEST,
                    "Bad request",
                    "validation_failed",
                    "Enter an email address.",
                    new ApiProblem.Field("email", "Enter an email address."));
        }
        return address;
    }

    private static String name(String raw) {
        if (raw == null || raw.isBlank() || raw.trim().length() > 120) {
            throw problem(
                    HttpStatus.BAD_REQUEST,
                    "Bad request",
                    "validation_failed",
                    "Enter a name.",
                    new ApiProblem.Field("displayName", "Enter a name."));
        }
        return raw.trim();
    }

    private static ApiProblem problem(
            HttpStatus status, String title, String code, String detail, ApiProblem.Field field) {
        return new ApiProblem(status, title, code, detail, List.of(field));
    }

    private static ApiProblem problem(HttpStatus status, String title, String code, String detail) {
        return new ApiProblem(status, title, code, detail);
    }
}
