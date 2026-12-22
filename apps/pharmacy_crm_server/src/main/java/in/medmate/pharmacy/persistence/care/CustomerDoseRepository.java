package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.CustomerDose;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerDoseRepository extends JpaRepository<CustomerDose, UUID> {

  Optional<CustomerDose> findByIdAndAccountId(UUID id, UUID accountId);

  Optional<CustomerDose> findByMedicineIdAndScheduledOnAndScheduledAt(
      UUID medicineId, LocalDate scheduledOn, LocalTime scheduledAt);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      value =
          """
          insert into customer_dose
            (id, account_id, medicine_id, member_id, scheduled_on, scheduled_at, status)
          values
            (:id, :accountId, :medicineId, :memberId, :scheduledOn, :scheduledAt, 'pending')
          on conflict (medicine_id, scheduled_on, scheduled_at) do nothing
          """,
      nativeQuery = true)
  int insertPending(
      @Param("id") UUID id,
      @Param("accountId") UUID accountId,
      @Param("medicineId") UUID medicineId,
      @Param("memberId") UUID memberId,
      @Param("scheduledOn") LocalDate scheduledOn,
      @Param("scheduledAt") LocalTime scheduledAt);

  List<CustomerDose> findByAccountIdAndScheduledOn(UUID accountId, LocalDate day);

  List<CustomerDose> findByAccountIdAndScheduledOnBetween(
      UUID accountId, LocalDate start, LocalDate end);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update CustomerDose dose
      set dose.status = :status, dose.actedAt = :actedAt, dose.unitsRemoved = :unitsRemoved
      where dose.id = :id and dose.accountId = :accountId and dose.status = :expected
      """)
  int changeStatus(
      @Param("id") UUID id,
      @Param("accountId") UUID accountId,
      @Param("expected") String expected,
      @Param("status") String status,
      @Param("actedAt") Instant actedAt,
      @Param("unitsRemoved") BigDecimal unitsRemoved);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      delete from CustomerDose dose
      where dose.medicineId = :medicineId
        and dose.accountId = :accountId
        and dose.status = 'pending'
        and dose.scheduledOn >= :day
      """)
  void deletePendingFrom(
      @Param("medicineId") UUID medicineId,
      @Param("accountId") UUID accountId,
      @Param("day") LocalDate day);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from CustomerDose dose where dose.accountId = :accountId")
  void deleteByAccountId(@Param("accountId") UUID accountId);
}
