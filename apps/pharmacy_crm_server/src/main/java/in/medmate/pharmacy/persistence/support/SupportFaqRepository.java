package in.medmate.pharmacy.persistence.support;

import in.medmate.pharmacy.domain.support.SupportFaq;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SupportFaqRepository extends JpaRepository<SupportFaq, UUID> {

  List<SupportFaq> findAllByOrderByPositionAscIdAsc();

  List<SupportFaq> findByPublishedTrueOrderByPositionAscIdAsc();

  @Query("select coalesce(max(faq.position), 0) from SupportFaq faq")
  Integer maxPosition();
}
