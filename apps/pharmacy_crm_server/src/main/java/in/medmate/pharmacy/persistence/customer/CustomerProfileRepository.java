package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.CustomerProfile;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CustomerProfileRepository extends JpaRepository<CustomerProfile, UUID> {

  @Modifying(flushAutomatically = true)
  @Query("delete from CustomerProfile row where row.accountId = :accountId")
  int deleteRow(UUID accountId);
}
