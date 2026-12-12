package in.medmate.clinic_server.identity;

import in.medmate.clinic_server.shared.ApiProblem;
import java.time.Clock;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "it"})
public class UserService {

    private final IdentityStore accounts;
    private final Clock clock;

    public UserService(IdentityStore accounts, Clock clock) {
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional
    public IdentityResponses.Account create(
            AccountPrincipal caller, String displayName, String email, String phone, String role) {
        if (!UserRules.isMaster(caller.accountType(), caller.role())) {
            throw new ApiProblem(
                    HttpStatus.FORBIDDEN, "Forbidden", "forbidden", "Only the clinic master can add staff.");
        }
        UserRole staff = UserRules.staffRole(role);
        if (staff == null) {
            throw new ApiProblem(
                    HttpStatus.BAD_REQUEST,
                    "Bad request",
                    "role_not_allowed",
                    "Choose admin, reception, nurse, lab, or accounts.");
        }
        String name = name(displayName);
        String address = address(email);
        String mobile = mobile(phone);
        if (accounts.findByPhone(mobile).isPresent()) {
            throw new ApiProblem(
                    HttpStatus.CONFLICT, "Conflict", "phone_taken", "An account already uses this phone number.");
        }
        if (accounts.findByEmail(address).isPresent()) {
            throw new ApiProblem(HttpStatus.CONFLICT, "Conflict", "email_taken", "An account already uses this email.");
        }
        UUID id = UUID.randomUUID();
        accounts.insertAccount(id, mobile, address, name, AccountType.USER, staff, caller.id(), clock.instant());
        return IdentityResponses.Account.from(accounts.findById(id).orElseThrow());
    }

    private static String mobile(String raw) {
        String phone = PhoneNumbers.normalize(raw);
        if (phone == null) {
            throw new ApiProblem(
                    HttpStatus.BAD_REQUEST, "Bad request", "phone_invalid", "Enter an Indian mobile number.");
        }
        return phone;
    }

    private static String address(String raw) {
        String email = Emails.normalize(raw);
        if (email == null) {
            throw new ApiProblem(
                    HttpStatus.BAD_REQUEST,
                    "Bad request",
                    "validation_failed",
                    "Enter an email address.",
                    java.util.List.of(new ApiProblem.Field("email", "Enter an email address.")));
        }
        return email;
    }

    private static String name(String raw) {
        if (raw == null || raw.isBlank() || raw.trim().length() > 120) {
            throw new ApiProblem(
                    HttpStatus.BAD_REQUEST,
                    "Bad request",
                    "validation_failed",
                    "Enter a name.",
                    java.util.List.of(new ApiProblem.Field("displayName", "Enter a name.")));
        }
        return raw.trim();
    }
}
