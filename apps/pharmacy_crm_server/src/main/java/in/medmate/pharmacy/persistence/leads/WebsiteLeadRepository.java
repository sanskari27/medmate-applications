package in.medmate.pharmacy.persistence.leads;

import in.medmate.pharmacy.domain.leads.WebsiteLead;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WebsiteLeadRepository extends JpaRepository<WebsiteLead, UUID> {

  long countByClientIpAndCreatedAtGreaterThanEqual(String clientIp, Instant createdAt);

  @Query(
      """
      select lead from WebsiteLead lead
      where (coalesce(:status, lead.status) = lead.status)
        and (coalesce(:site, lead.site) = lead.site)
        and (coalesce(:formType, lead.formType) = lead.formType)
      """)
  Page<WebsiteLead> search(
      @Param("status") String status,
      @Param("site") String site,
      @Param("formType") String formType,
      Pageable pageable);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select lead from WebsiteLead lead where lead.id = :id")
  Optional<WebsiteLead> lockById(@Param("id") UUID id);
}
