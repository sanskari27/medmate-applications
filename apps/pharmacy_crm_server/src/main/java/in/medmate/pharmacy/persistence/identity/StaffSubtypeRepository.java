package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.StaffSubtypeRow;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface StaffSubtypeRepository extends JpaRepository<StaffSubtypeRow, UUID> {

  List<StaffSubtypeRow> findByAccountId(UUID accountId);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from StaffSubtypeRow row where row.accountId = :accountId")
  void deleteByAccountId(UUID accountId);
}
