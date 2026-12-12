package in.medmate.clinic_server.identity;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile({"local", "prod", "it"})
public class OtpAttempts {

    private final IdentityStore accounts;

    public OtpAttempts(IdentityStore accounts) {
        this.accounts = accounts;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void increment(String phone, OtpPurpose purpose) {
        accounts.incrementOtpAttempts(phone, purpose);
    }
}
