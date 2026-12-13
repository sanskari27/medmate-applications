package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.CustomerProfile;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerProfileRepository extends JpaRepository<CustomerProfile, UUID> {}
