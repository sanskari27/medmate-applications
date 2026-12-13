package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderWalletEntry;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderWalletEntryRepository extends JpaRepository<RiderWalletEntry, UUID> {

  boolean existsByAccountIdAndOrderId(UUID accountId, UUID orderId);

  List<RiderWalletEntry> findByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);
}
