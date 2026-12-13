package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.WalletEntry;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletEntryRepository extends JpaRepository<WalletEntry, UUID> {

  boolean existsByCustomerIdAndKind(UUID customerId, String kind);

  void deleteByCustomerId(UUID customerId);
}
