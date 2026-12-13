package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.PartnerInterest;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PartnerInterestRepository extends JpaRepository<PartnerInterest, UUID> {

  void deleteByAccountId(UUID accountId);
}
