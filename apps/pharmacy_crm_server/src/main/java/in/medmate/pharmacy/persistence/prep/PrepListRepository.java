package in.medmate.pharmacy.persistence.prep;

import in.medmate.pharmacy.domain.prep.PrepList;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PrepListRepository extends JpaRepository<PrepList, UUID> {

  List<PrepList> findByOwnerAccountIdOrderByUpdatedAtDescIdDesc(UUID ownerAccountId);

  Optional<PrepList> findByIdAndOwnerAccountId(UUID id, UUID ownerAccountId);

  boolean existsByOwnerAccountIdAndNameKey(UUID ownerAccountId, String nameKey);

  boolean existsByOwnerAccountIdAndNameKeyAndIdNot(UUID ownerAccountId, String nameKey, UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select list from PrepList list where list.id = :id and list.ownerAccountId = :owner")
  Optional<PrepList> lock(@Param("owner") UUID ownerAccountId, @Param("id") UUID id);
}
