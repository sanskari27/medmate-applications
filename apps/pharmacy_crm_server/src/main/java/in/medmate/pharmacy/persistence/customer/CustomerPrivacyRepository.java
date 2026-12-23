package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.CustomerPrivacy;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CustomerPrivacyRepository extends JpaRepository<CustomerPrivacy, UUID> {

  @Modifying(flushAutomatically = true)
  @Query("delete from CustomerPrivacy row where row.accountId = :accountId")
  int deleteRow(UUID accountId);
}
