package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrderLine;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerOrderLineRepository extends JpaRepository<CustomerOrderLine, UUID> {

  List<CustomerOrderLine> findByOrderIdOrderByIdAsc(UUID orderId);

  List<CustomerOrderLine> findByOrderIdInOrderByIdAsc(Collection<UUID> orderIds);

  /** Packs promised to orders that are placed but not yet billed. */
  @Query(
      """
      select coalesce(sum(line.qty), 0) from CustomerOrderLine line, CustomerOrder o
      where o.id = line.orderId and o.status in :statuses
        and line.pharmacyId = :pharmacyId and line.productId = :productId
      """)
  long reserved(
      @Param("pharmacyId") UUID pharmacyId,
      @Param("productId") String productId,
      @Param("statuses") Collection<String> statuses);

  /** Packs of one medicine that other orders took from the same prescription. */
  @Query(
      """
      select coalesce(sum(line.qty), 0) from CustomerOrderLine line, CustomerOrder o
      where o.id = line.orderId and o.prescriptionUploadId = :uploadId and o.id <> :orderId
        and line.productId = :productId and line.requiresPrescription = true
        and o.status not in :unused
      """)
  long prescribed(
      @Param("uploadId") UUID uploadId,
      @Param("orderId") UUID orderId,
      @Param("productId") String productId,
      @Param("unused") Collection<String> unused);
}
