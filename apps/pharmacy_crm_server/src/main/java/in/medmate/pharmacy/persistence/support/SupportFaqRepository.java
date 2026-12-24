package in.medmate.pharmacy.persistence.support;

import in.medmate.pharmacy.domain.support.SupportFaq;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportFaqRepository extends JpaRepository<SupportFaq, UUID> {

  List<SupportFaq> findAllByOrderByPositionAscIdAsc();

  List<SupportFaq> findByPublishedTrueOrderByPositionAscIdAsc();

  @Query("select coalesce(max(faq.position), 0) from SupportFaq faq")
  Integer maxPosition();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select faq from SupportFaq faq where faq.id = :id")
  Optional<SupportFaq> lockById(@Param("id") UUID id);

  /** In the order of the id, so that two people who sort at once cannot block each other. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select faq from SupportFaq faq order by faq.id")
  List<SupportFaq> lockAll();
}
