package in.medmate.pharmacy.persistence.identity;

import in.medmate.pharmacy.domain.identity.EmailConfirmation;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailConfirmationRepository extends JpaRepository<EmailConfirmation, UUID> {

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("delete from EmailConfirmation c where c.expiresAt < :before")
  int deleteExpired(@Param("before") Instant before);
}
