package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderLocation;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderLocationRepository extends JpaRepository<RiderLocation, UUID> {}
