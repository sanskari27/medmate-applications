package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.DeliveryAddress;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryAddressRepository extends JpaRepository<DeliveryAddress, UUID> {

  List<DeliveryAddress> findByAccountIdOrderByUpdatedAtDescIdDesc(UUID accountId);

  Optional<DeliveryAddress> findByIdAndAccountId(UUID id, UUID accountId);

  Optional<DeliveryAddress> findByAccountIdAndSelectedTrue(UUID accountId);

  long countByAccountId(UUID accountId);

  void deleteByAccountId(UUID accountId);
}
