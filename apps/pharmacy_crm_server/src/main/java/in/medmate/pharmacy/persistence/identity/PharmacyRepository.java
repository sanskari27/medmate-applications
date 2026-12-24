package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.Pharmacy;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PharmacyRepository extends JpaRepository<Pharmacy, UUID> {

  Optional<Pharmacy> findByOwnerAccountId(UUID ownerAccountId);

  List<Pharmacy> findByVerificationStatus(String verificationStatus);

  long countByIdIn(Collection<UUID> ids);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select pharmacy from Pharmacy pharmacy where pharmacy.id = :id")
  Optional<Pharmacy> lockById(@Param("id") UUID id);

  /** The owner list filters. An empty string turns a filter off. */
  String OWNERS =
      """
      select p from Pharmacy p, Account o
      where o.id = p.ownerAccountId
        and (:text = ''
          or lower(p.name) like :text escape '\\'
          or lower(p.city) like :text escape '\\'
          or lower(cast(p.id as string)) like :text escape '\\'
          or o.phone like :phone escape '\\')
        and (:status = '' or p.verificationStatus = :status)
        and (:block = ''
          or (:block = 'blocked' and o.disabled = true)
          or (:block = 'requested' and o.disabled = false and exists (
            select r.id from PharmacyBlockRequest r
            where r.pharmacyId = p.id and r.status = 'open'))
          or (:block = 'clear' and o.disabled = false and not exists (
            select r.id from PharmacyBlockRequest r
            where r.pharmacyId = p.id and r.status = 'open')))
      """;

  @Query(
      OWNERS
          + " order by case when p.name is null or p.name = '' then 1 else 0 end,"
          + " lower(p.name), p.id")
  Page<Pharmacy> ownersByName(
      @Param("text") String text,
      @Param("phone") String phone,
      @Param("status") String status,
      @Param("block") String block,
      Pageable pageable);

  @Query(OWNERS + " order by p.createdAt desc, p.id")
  Page<Pharmacy> ownersByNewest(
      @Param("text") String text,
      @Param("phone") String phone,
      @Param("status") String status,
      @Param("block") String block,
      Pageable pageable);

  @Query(
      """
      select pharmacy.id as id,
             pharmacy.name as name,
             pharmacy.address as address,
             pharmacy.city as city,
             pharmacy.latitude as latitude,
             pharmacy.longitude as longitude,
             pharmacy.acceptOnlineOrders as acceptOnlineOrders
      from Pharmacy pharmacy
      where pharmacy.verificationStatus = 'approved'
        and pharmacy.latitude is not null
        and pharmacy.longitude is not null
        and exists (
          select owner.id from Account owner
          where owner.id = pharmacy.ownerAccountId and owner.disabled = false)
      """)
  List<PharmacyPin> pins();

  @Query(
      """
      select count(owner) > 0 from Account owner, Pharmacy pharmacy
      where pharmacy.id = :id and owner.id = pharmacy.ownerAccountId and owner.disabled = true
      """)
  boolean blocked(@Param("id") UUID id);

  @Query(
      """
      select pharmacy from Pharmacy pharmacy
      where pharmacy.verificationStatus in :statuses or pharmacy.recheckStatus in :statuses
      order by pharmacy.submittedAt asc, pharmacy.id asc
      """)
  Page<Pharmacy> waiting(@Param("statuses") Collection<String> statuses, Pageable pageable);
}
