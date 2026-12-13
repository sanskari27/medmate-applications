package in.medmate.pharmacy.persistence.prep;

import in.medmate.pharmacy.domain.prep.PrepList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrepListRepository extends JpaRepository<PrepList, UUID> {

  List<PrepList> findByOwnerAccountIdOrderByUpdatedAtDescIdDesc(UUID ownerAccountId);

  Optional<PrepList> findByIdAndOwnerAccountId(UUID id, UUID ownerAccountId);

  boolean existsByOwnerAccountIdAndNameKey(UUID ownerAccountId, String nameKey);

  boolean existsByOwnerAccountIdAndNameKeyAndIdNot(UUID ownerAccountId, String nameKey, UUID id);
}
