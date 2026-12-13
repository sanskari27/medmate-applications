package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.PinCredential;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PinCredentialRepository extends JpaRepository<PinCredential, UUID> {}
