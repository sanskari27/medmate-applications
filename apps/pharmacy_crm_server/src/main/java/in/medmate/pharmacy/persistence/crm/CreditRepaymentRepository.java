package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.CreditRepayment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditRepaymentRepository extends JpaRepository<CreditRepayment, UUID> {

  Optional<CreditRepayment> findByPharmacyIdAndPhoneAndIdempotencyKey(
      UUID pharmacyId, String phone, String idempotencyKey);

  List<CreditRepayment> findByPharmacyIdAndPhoneOrderByRecordedAtDesc(
      UUID pharmacyId, String phone);

  List<CreditRepayment> findByPharmacyId(UUID pharmacyId);
}
