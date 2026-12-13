package in.medmate.pharmacy.persistence.cart;

import in.medmate.pharmacy.domain.cart.CustomerCartLine;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerCartLineRepository extends JpaRepository<CustomerCartLine, UUID> {

  List<CustomerCartLine> findByAccountIdOrderByProductIdAsc(UUID accountId);

  Optional<CustomerCartLine> findByAccountIdAndProductId(UUID accountId, String productId);

  long countByAccountId(UUID accountId);

  void deleteByAccountIdAndProductId(UUID accountId, String productId);
}
