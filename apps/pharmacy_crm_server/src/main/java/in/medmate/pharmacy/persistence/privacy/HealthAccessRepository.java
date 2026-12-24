package in.medmate.pharmacy.persistence.privacy;

import in.medmate.pharmacy.domain.privacy.HealthAccess;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Adds and reads. The database refuses to change or delete a row. */
public interface HealthAccessRepository extends Repository<HealthAccess, UUID> {

  HealthAccess save(HealthAccess row);

  /** An empty text turns a filter off, and {@code everybody} the one for the person concerned. */
  @Query(
      """
      select v from HealthAccess v
      where v.viewedAt >= :from and v.viewedAt < :to
        and (:everybody = true or v.subjectAccountId in :subjects)
        and (:kind = '' or v.kind = :kind)
        and (:person = ''
          or cast(v.actorAccountId as string) = :person
          or exists (select a.id from Account a
            where a.id = v.actorAccountId and lower(a.displayName) like :name escape '\\'))
      order by v.viewedAt desc, v.id desc
      """)
  Page<HealthAccess> search(
      @Param("from") Instant from,
      @Param("to") Instant to,
      @Param("everybody") boolean everybody,
      @Param("subjects") Collection<UUID> subjects,
      @Param("kind") String kind,
      @Param("person") String person,
      @Param("name") String name,
      Pageable page);
}
