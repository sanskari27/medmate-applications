package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.LoyaltyRedemption;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoyaltyRedemptionRepository extends JpaRepository<LoyaltyRedemption, UUID> {

  List<LoyaltyRedemption> findByPharmacyIdAndPhoneOrderByRecordedAtDesc(
      UUID pharmacyId, String phone);
}
