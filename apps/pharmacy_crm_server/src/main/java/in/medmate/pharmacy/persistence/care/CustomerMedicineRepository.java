package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.CustomerMedicine;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerMedicineRepository extends JpaRepository<CustomerMedicine, UUID> {

  List<CustomerMedicine> findByAccountIdAndCompletedAtIsNull(UUID accountId);

  Optional<CustomerMedicine> findByIdAndAccountId(UUID id, UUID accountId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      select medicine from CustomerMedicine medicine
      where medicine.id = :id and medicine.accountId = :accountId
      """)
  Optional<CustomerMedicine> lock(@Param("id") UUID id, @Param("accountId") UUID accountId);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update CustomerMedicine medicine
      set medicine.completedAt = :completedAt,
          medicine.reminders = false,
          medicine.endsOn = :endsOn,
          medicine.updatedAt = :completedAt
      where medicine.id = :id and medicine.accountId = :accountId and medicine.completedAt is null
      """)
  int complete(
      @Param("id") UUID id,
      @Param("accountId") UUID accountId,
      @Param("endsOn") LocalDate endsOn,
      @Param("completedAt") Instant completedAt);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from CustomerMedicine medicine where medicine.accountId = :accountId")
  void deleteByAccountId(@Param("accountId") UUID accountId);
}
