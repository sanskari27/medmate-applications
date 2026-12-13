package in.medmate.pharmacy.persistence.prep;

import in.medmate.pharmacy.domain.prep.PrepLine;
import in.medmate.pharmacy.domain.prep.PrepLine.Key;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PrepLineRepository extends JpaRepository<PrepLine, Key> {

  List<PrepLine> findByListIdOrderByPositionAsc(UUID listId);

  long countByListId(UUID listId);

  @Query(
      """
      select line.listId, count(line) from PrepLine line
      where line.listId in :ids group by line.listId
      """)
  List<Object[]> counts(@Param("ids") Collection<UUID> ids);

  @Modifying(flushAutomatically = true)
  @Query("delete from PrepLine line where line.listId = :listId")
  void deleteForList(@Param("listId") UUID listId);
}
