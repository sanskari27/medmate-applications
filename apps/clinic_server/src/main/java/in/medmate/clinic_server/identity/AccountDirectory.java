package in.medmate.clinic_server.identity;

import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "prod"})
public class AccountDirectory {

    private final IdentityStore accounts;
    private final ClinicStore clinics;

    public AccountDirectory(IdentityStore accounts, ClinicStore clinics) {
        this.accounts = accounts;
        this.clinics = clinics;
    }

    public AccountPrincipal load(UUID id) {
        return accounts.findAccount(id).map(this::principal).orElse(null);
    }

    public AccountPrincipal load(IdentityStore.AccountRow account) {
        return principal(account);
    }

    private AccountPrincipal principal(IdentityStore.AccountRow account) {
        UUID clinicId = null;
        ClinicRole role = null;
        VerificationStatus status = null;
        if (account.type() == AccountType.CLINIC) {
            ClinicStore.ClinicRow owned = clinics.findByOwner(account.id()).orElse(null);
            if (owned != null) {
                clinicId = owned.id();
                role = ClinicRole.OWNER;
                status = owned.status();
            } else {
                UUID memberOf = clinics.membership(account.id()).orElse(null);
                if (memberOf != null) {
                    ClinicStore.ClinicRow clinic = clinics.findById(memberOf).orElseThrow();
                    clinicId = clinic.id();
                    role = ClinicRole.STAFF;
                    status = clinic.status();
                }
            }
        }
        boolean pinSet = accounts.pinHash(account.id()).isPresent();
        return new AccountPrincipal(
                account.id(),
                account.phone(),
                account.type(),
                account.displayName(),
                account.disabled(),
                clinicId,
                role,
                status,
                pinSet);
    }
}
