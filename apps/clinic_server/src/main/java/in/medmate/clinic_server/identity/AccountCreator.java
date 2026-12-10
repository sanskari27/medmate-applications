package in.medmate.clinic_server.identity;

import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod"})
public class AccountCreator {

    private final IdentityStore accounts;
    private final ClinicStore clinics;

    public AccountCreator(IdentityStore accounts, ClinicStore clinics) {
        this.accounts = accounts;
        this.clinics = clinics;
    }

    @Transactional
    public IdentityStore.AccountRow createOwner(String phone, Instant now) {
        UUID id = UUID.randomUUID();
        accounts.insertAccount(id, phone, AccountType.CLINIC, null, now);
        clinics.insertClinic(UUID.randomUUID(), id, now);
        return accounts.findAccount(id).orElseThrow();
    }

    @Transactional
    public IdentityStore.AccountRow create(String phone, AccountType type, Instant now) {
        UUID id = UUID.randomUUID();
        accounts.insertAccount(id, phone, type, null, now);
        return accounts.findAccount(id).orElseThrow();
    }
}
