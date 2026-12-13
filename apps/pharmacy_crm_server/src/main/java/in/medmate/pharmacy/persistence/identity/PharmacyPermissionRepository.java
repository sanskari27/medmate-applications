package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.PharmacyPermission;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PharmacyPermissionRepository extends JpaRepository<PharmacyPermission, UUID> {

  List<PharmacyPermission> findByAccountId(UUID accountId);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from PharmacyPermission row where row.accountId = :accountId")
  void deleteByAccountId(UUID accountId);
}
