package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.CustomerPrescriptionLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerPrescriptionLineRepository
    extends JpaRepository<CustomerPrescriptionLine, UUID> {

  List<CustomerPrescriptionLine> findByPrescriptionIdIn(Collection<UUID> ids);

  List<CustomerPrescriptionLine> findByPrescriptionIdOrderByNameAscIdAsc(UUID prescriptionId);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update CustomerPrescriptionLine line
      set line.scheduled = true
      where line.id = :id and line.prescriptionId = :prescriptionId and line.scheduled = false
      """)
  int claim(@Param("id") UUID id, @Param("prescriptionId") UUID prescriptionId);
}
