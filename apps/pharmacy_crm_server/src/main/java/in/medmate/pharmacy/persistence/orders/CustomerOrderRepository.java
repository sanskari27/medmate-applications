package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.CustomerOrder;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from CustomerOrder o where o.id = :id")
  Optional<CustomerOrder> lock(@Param("id") UUID id);

  List<CustomerOrder> findByAccountIdInAndCheckoutKeyInOrderByIdAsc(
      Collection<UUID> accountIds, Collection<String> checkoutKeys);

  List<CustomerOrder> findByAccountIdAndCheckoutKeyOrderByIdAsc(UUID accountId, String checkoutKey);

  List<CustomerOrder> findTop100ByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);

  List<CustomerOrder> findByStatus(String status);

  List<CustomerOrder> findByRiderAccountIdAndStatusIn(
      UUID riderAccountId, Collection<String> statuses);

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
        and sale.id in (
          select shop.orderId from CustomerOrderPharmacy shop
          where shop.pharmacyId = :pharmacyId)
      order by sale.createdAt desc, sale.id desc
      """)
  List<CustomerOrder> forPharmacy(
      @Param("pharmacyId") UUID pharmacyId,
      @Param("statuses") Collection<String> statuses,
      Pageable page);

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

  @Query("select o.id from CustomerOrder o where o.accountId = :accountId and o.status = :status")
  List<UUID> waitingOfCustomer(@Param("accountId") UUID accountId, @Param("status") String status);

  @Query(
      """
      select o.id from CustomerOrder o
      where o.status = :status
        and o.id in (
          select shop.orderId from CustomerOrderPharmacy shop
          where shop.pharmacyId = :pharmacyId)
      order by o.id
      """)
  List<UUID> waitingOfPharmacy(
      @Param("pharmacyId") UUID pharmacyId, @Param("status") String status);

  @Query(
      """
      select o.id from CustomerOrder o
      where o.status = :status and o.updatedAt < :before
      order by o.updatedAt
      """)
  List<UUID> staleIds(@Param("status") String status, @Param("before") Instant before, Limit limit);

  /** A cart over two shops makes two orders, so checkouts are counted. */
  @Query(
      """
      select count(distinct o.checkoutKey) from CustomerOrder o
      where o.accountId = :accountId and o.status not in :closed
      """)
  long openCheckouts(
      @Param("accountId") UUID accountId, @Param("closed") Collection<String> closed);

  boolean existsByAccountIdAndStatusNotIn(UUID accountId, Collection<String> statuses);

  /** The city stays for reports. The rest of the address belonged to the person. */
  @Modifying(flushAutomatically = true)
  @Query(
      """
      update CustomerOrder o
      set o.shipTo.label = null, o.shipTo.line1 = null, o.shipTo.line2 = null,
          o.shipTo.landmark = null, o.shipTo.receiverName = null, o.shipTo.receiverPhone = null,
          o.deliveryInstructions = null, o.customerLatitude = null, o.customerLongitude = null
      where o.accountId = :accountId
      """)
  int forgetPlaces(@Param("accountId") UUID accountId);
}
