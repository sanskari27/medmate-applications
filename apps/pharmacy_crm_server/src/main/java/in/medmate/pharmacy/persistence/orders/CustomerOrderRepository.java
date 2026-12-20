package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrder;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from CustomerOrder o where o.id = :id")
  Optional<CustomerOrder> lock(@Param("id") UUID id);

  List<CustomerOrder> findByAccountIdAndCheckoutKeyOrderByIdAsc(UUID accountId, String checkoutKey);

  List<CustomerOrder> findTop100ByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);

  List<CustomerOrder> findByStatus(String status);

  boolean existsByRiderAccountIdAndStatusIn(UUID riderAccountId, Collection<String> statuses);

  Optional<CustomerOrder> findByCashfreeOrderId(String cashfreeOrderId);

  @Query(
      """
      select sale from CustomerOrder sale
      where sale.status in :statuses
        and sale.id in (
          select shop.orderId from CustomerOrderPharmacy shop
          where shop.pharmacyId = :pharmacyId)
      order by sale.createdAt desc, sale.id desc
      """)
  List<CustomerOrder> forPharmacy(
      @Param("pharmacyId") UUID pharmacyId, @Param("statuses") Collection<String> statuses);

  @Query(
      """
      select sale from CustomerOrder sale
      where sale.status in :statuses
        and exists (
          select line.id from CustomerOrderLine line
          where line.orderId = sale.id and line.requiresPrescription = true)
      order by sale.createdAt desc, sale.id desc
      """)
  List<CustomerOrder> prescriptions(
      @Param("statuses") Collection<String> statuses, Pageable pageable);
}
