package in.medmate.pharmacy.persistence.support;

import in.medmate.pharmacy.domain.support.MessageRow;
import in.medmate.pharmacy.domain.support.SupportMessage;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, UUID> {

  @Query(
      """
      select new in.medmate.pharmacy.domain.support.MessageRow(
        message.id, message.authorId, message.body, message.createdAt, message.imageType)
      from SupportMessage message
      where message.caseId = :caseId
      order by message.createdAt asc, message.id asc
      """)
  List<MessageRow> findTexts(@Param("caseId") UUID caseId);
}
