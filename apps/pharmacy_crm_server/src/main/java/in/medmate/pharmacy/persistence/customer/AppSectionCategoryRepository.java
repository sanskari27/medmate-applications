package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.AppSectionCategory;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppSectionCategoryRepository extends JpaRepository<AppSectionCategory, UUID> {

  List<AppSectionCategory> findBySectionIdInOrderByPositionAsc(Collection<UUID> sectionIds);

  void deleteBySectionId(UUID sectionId);
}
