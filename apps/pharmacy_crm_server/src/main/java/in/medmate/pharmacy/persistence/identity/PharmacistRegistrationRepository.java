package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.PharmacistRegistration;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PharmacistRegistrationRepository
    extends JpaRepository<PharmacistRegistration, UUID> {}
