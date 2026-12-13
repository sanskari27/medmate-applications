package in.medmate.pharmacy.persistence.cart;

import in.medmate.pharmacy.domain.cart.CustomerCartPharmacy;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerCartPharmacyRepository extends JpaRepository<CustomerCartPharmacy, UUID> {

  List<CustomerCartPharmacy> findByAccountIdOrderByPharmacyIdAsc(UUID accountId);

  void deleteByAccountId(UUID accountId);
}
