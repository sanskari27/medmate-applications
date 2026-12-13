package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.CustomerMedicineTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerMedicineTimeRepository extends JpaRepository<CustomerMedicineTime, UUID> {

  List<CustomerMedicineTime> findByMedicineIdIn(Collection<UUID> medicineIds);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from CustomerMedicineTime time where time.medicineId = :medicineId")
  void deleteForMedicine(@Param("medicineId") UUID medicineId);
}
