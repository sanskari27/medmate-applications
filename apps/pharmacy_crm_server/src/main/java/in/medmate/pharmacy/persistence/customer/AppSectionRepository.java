package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.AppSection;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppSectionRepository extends JpaRepository<AppSection, UUID> {

  boolean existsByTitleKeyAndIdNot(String titleKey, UUID id);

  List<AppSection> findByPublishedTrueOrderByPositionAscTitleKeyAscIdAsc();

  List<AppSection> findAllByOrderByPositionAscTitleKeyAscIdAsc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select section from AppSection section where section.id = :id")
  Optional<AppSection> lockById(@Param("id") UUID id);
}
