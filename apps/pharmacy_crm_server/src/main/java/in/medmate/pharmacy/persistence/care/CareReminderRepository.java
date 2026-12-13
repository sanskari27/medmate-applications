package in.medmate.pharmacy.persistence.care;

import in.medmate.pharmacy.domain.care.CareReminder;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CareReminderRepository extends JpaRepository<CareReminder, UUID> {

  boolean existsByDoseId(UUID doseId);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from CareReminder reminder where reminder.accountId = :accountId")
  void deleteByAccountId(@Param("accountId") UUID accountId);
}
