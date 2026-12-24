package in.medmate.pharmacy.persistence.orders;

import in.medmate.pharmacy.domain.orders.PayoutMovement;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PayoutMovementRepository extends Repository<PayoutMovement, UUID> {

  /** Since when a shop owes money to MedMate. */
  interface Below {
    UUID getPharmacyId();

    Instant getSince();

    BigDecimal getBalance();
  }

  /** What MedMate owes the shop now. */
  @Query("select coalesce(sum(m.amount), 0) from PayoutMovement m where m.pharmacyId = :pharmacy")
  BigDecimal balance(@Param("pharmacy") UUID pharmacyId);

  /** What MedMate owed the shop at this moment. Below zero the shop owes MedMate. */
  @Query(
      """
      select coalesce(sum(m.amount), 0) from PayoutMovement m
      where m.pharmacyId = :pharmacy and m.at < :until
      """)
  BigDecimal balance(@Param("pharmacy") UUID pharmacyId, @Param("until") Instant until);

  @Query(
      """
      select m from PayoutMovement m
      where m.pharmacyId = :pharmacy and m.at >= :from and m.at < :until
      order by m.at, m.id
      """)
  List<PayoutMovement> between(
      @Param("pharmacy") UUID pharmacyId,
      @Param("from") Instant from,
      @Param("until") Instant until,
      Limit limit);

  /** Of these shops the ones with a balance below zero, how much, and since when. */
  @Query(
      value =
          """
          select pharmacy_id as "pharmacyId", min(at) as since,
                 (array_agg(after order by at desc))[1] as balance
          from (
            select pharmacy_id, at, after,
                   max(at) filter (where after >= 0) over (partition by pharmacy_id) as fine
            from (
              select distinct pharmacy_id, at,
                     sum(amount) over (partition by pharmacy_id order by at) as after
              from payout_movement where pharmacy_id in (:pharmacies)
            ) balance
          ) seen
          where after < 0 and (fine is null or at > fine)
          group by pharmacy_id
          """,
      nativeQuery = true)
  List<Below> below(@Param("pharmacies") Collection<UUID> pharmacyIds);
}
