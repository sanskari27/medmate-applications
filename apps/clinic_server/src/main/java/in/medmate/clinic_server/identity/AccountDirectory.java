package in.medmate.clinic_server.identity;

import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "prod", "it"})
public class AccountDirectory {

    private final IdentityStore accounts;

    public AccountDirectory(IdentityStore accounts) {
        this.accounts = accounts;
    }

    public AccountPrincipal load(UUID id) {
        return accounts.findById(id).orElse(null);
    }
}
