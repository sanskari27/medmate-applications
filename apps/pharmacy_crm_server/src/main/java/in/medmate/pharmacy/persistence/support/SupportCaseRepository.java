package in.medmate.pharmacy.persistence.support;

import in.medmate.pharmacy.domain.support.SupportCase;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportCaseRepository extends JpaRepository<SupportCase, UUID> {

  @Query(value = "select nextval('support_ticket_seq')", nativeQuery = true)
  Number nextTicketNumber();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select item from SupportCase item where item.id = :id")
  Optional<SupportCase> lockById(@Param("id") UUID id);

  List<SupportCase> findByAssigneeIdAndStatusOrderByCreatedAtAsc(UUID assigneeId, String status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select item from SupportCase item where item.assigneeId = :person and item.status = 'open'"
          + " order by item.id")
  List<SupportCase> lockTakenBy(@Param("person") UUID person);

  void deleteByOpenedByAndPharmacyIdIsNull(UUID openedBy);

  Page<SupportCase> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

  Page<SupportCase> findByPharmacyIdOrderByCreatedAtDescIdDesc(UUID pharmacyId, Pageable pageable);

  Page<SupportCase> findByOpenedByAndPharmacyIdIsNullOrderByCreatedAtDescIdDesc(
      UUID openedBy, Pageable pageable);

  Page<SupportCase> findByStatus(String status, Pageable pageable);

  Page<SupportCase> findByPharmacyIdAndStatus(UUID pharmacyId, String status, Pageable pageable);

  Page<SupportCase> findByOpenedByAndPharmacyIdIsNullAndStatus(
      UUID openedBy, String status, Pageable pageable);

  @Query(
      """
      select new in.medmate.pharmacy.persistence.support.OpenCase(
          item.pharmacyId, count(item))
      from SupportCase item
      where item.pharmacyId is not null and item.status <> 'resolved'
      group by item.pharmacyId
      """)
  List<OpenCase> openCases();
}
