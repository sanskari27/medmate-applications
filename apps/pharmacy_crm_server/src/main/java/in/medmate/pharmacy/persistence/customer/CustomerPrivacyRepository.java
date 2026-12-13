package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.CustomerPrivacy;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerPrivacyRepository extends JpaRepository<CustomerPrivacy, UUID> {}
