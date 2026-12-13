package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.CrmCampaign;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CrmCampaignRepository extends JpaRepository<CrmCampaign, UUID> {

  List<CrmCampaign> findByPharmacyIdOrderByRunAtDesc(UUID pharmacyId);
}
