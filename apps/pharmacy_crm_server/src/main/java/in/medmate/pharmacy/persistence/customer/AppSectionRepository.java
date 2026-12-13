package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.AppSection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppSectionRepository extends JpaRepository<AppSection, UUID> {

  boolean existsByTitleKeyAndIdNot(String titleKey, UUID id);

  List<AppSection> findByPublishedTrueOrderByPositionAscTitleKeyAscIdAsc();

  List<AppSection> findAllByOrderByPositionAscTitleKeyAscIdAsc();
}
