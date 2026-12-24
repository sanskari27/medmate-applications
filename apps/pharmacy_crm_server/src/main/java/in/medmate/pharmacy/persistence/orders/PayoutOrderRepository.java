package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PayoutOrder;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PayoutOrderRepository extends Repository<PayoutOrder, UUID> {

  /**
   * {@code unpaid} is everything that is not paid yet. {@code due} is only what the next payments
   * can contain, now or after the waiting time: not what is in a payment already or on hold.
   */
  String FILTER =
      """
      from PayoutOrder o
      where (:status = '' or :status = 'paid' and o.paymentStatus = 'paid'
          or :status = 'unpaid' and (o.paymentStatus is null or o.paymentStatus <> 'paid')
          or :status = 'due' and o.paymentId is null and o.held = false)
        and (:everyShop = true or o.pharmacyId = :pharmacy)
        and o.deliveredAt >= :from and o.deliveredAt < :until
      """;

  @Query(
      value = "select o " + FILTER + " order by o.deliveredAt desc, o.id desc",
      countQuery = "select count(o.id) " + FILTER)
  Page<PayoutOrder> search(
      @Param("status") String status,
      @Param("everyShop") boolean everyShop,
      @Param("pharmacy") UUID pharmacyId,
      @Param("from") Instant from,
      @Param("until") Instant until,
      Pageable page);

  Optional<PayoutOrder> findByIdAndPharmacyId(UUID id, UUID pharmacyId);
}
