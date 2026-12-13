package in.medmate.pharmacy.persistence.riders;

import in.medmate.pharmacy.domain.riders.RiderBonusStage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderBonusStageRepository extends JpaRepository<RiderBonusStage, Integer> {

  List<RiderBonusStage> findAllByOrderByOrderCountAsc();
}
