package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderPhoto;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderPhotoRepository extends JpaRepository<RiderPhoto, UUID> {

  List<RiderPhoto> findByAccountIdOrderByCreatedAtAscIdAsc(UUID accountId);

  Optional<RiderPhoto> findByIdAndAccountId(UUID id, UUID accountId);
}
