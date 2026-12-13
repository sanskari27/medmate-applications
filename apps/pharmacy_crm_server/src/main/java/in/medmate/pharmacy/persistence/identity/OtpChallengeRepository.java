package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.OtpChallenge;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, UUID> {

  Optional<OtpChallenge> findByPhoneAndAccountTypeAndPurpose(
      String phone, String accountType, String purpose);
}
