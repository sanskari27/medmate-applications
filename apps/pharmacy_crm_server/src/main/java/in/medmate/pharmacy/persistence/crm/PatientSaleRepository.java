package in.medmate.pharmacy.persistence.crm;

import in.medmate.pharmacy.domain.crm.PatientSale;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientSaleRepository extends JpaRepository<PatientSale, UUID> {

  Optional<PatientSale> findByPharmacyIdAndNumber(UUID pharmacyId, String number);

  List<PatientSale> findByPharmacyIdAndPhone(UUID pharmacyId, String phone);

  List<PatientSale> findByPharmacyId(UUID pharmacyId);
}
