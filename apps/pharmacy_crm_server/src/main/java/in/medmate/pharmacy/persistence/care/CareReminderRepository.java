package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.CareReminder;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CareReminderRepository extends JpaRepository<CareReminder, UUID> {

  boolean existsByDoseId(UUID doseId);

  Optional<CareReminder> findByDoseId(UUID doseId);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      value =
          """
          insert into care_reminder (id, account_id, dose_id, run_at)
          values (:id, :accountId, :doseId, :runAt)
          on conflict (dose_id) do nothing
          """,
      nativeQuery = true)
  int insertIgnore(
      @Param("id") UUID id,
      @Param("accountId") UUID accountId,
      @Param("doseId") UUID doseId,
      @Param("runAt") Instant runAt);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from CareReminder reminder where reminder.accountId = :accountId")
  void deleteByAccountId(@Param("accountId") UUID accountId);
}
