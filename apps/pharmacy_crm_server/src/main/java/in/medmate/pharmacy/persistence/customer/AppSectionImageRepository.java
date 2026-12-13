package in.medmate.pharmacy.persistence.customer;

import in.medmate.pharmacy.domain.customer.AppSectionImage;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppSectionImageRepository extends JpaRepository<AppSectionImage, UUID> {

  List<AppSectionImage> findByCategoryIdInOrderByPositionAsc(Collection<UUID> categoryIds);

  void deleteByCategoryIdIn(Collection<UUID> categoryIds);
}
