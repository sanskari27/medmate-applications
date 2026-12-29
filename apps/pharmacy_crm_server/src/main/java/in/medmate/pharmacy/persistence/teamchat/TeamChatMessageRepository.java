package in.medmate.pharmacy.persistence.teamchat;

import in.medmate.pharmacy.domain.teamchat.TeamChatMessage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TeamChatMessageRepository extends JpaRepository<TeamChatMessage, UUID> {

  List<TeamChatMessage> findByThreadIdOrderByCreatedAtAscIdAsc(UUID threadId);

  @Query(
      """
      select count(message) from TeamChatMessage message
      where message.threadId = :threadId
        and message.authorId <> :accountId
        and message.deletedAt is null
        and message.createdAt > :since
      """)
  long unread(
      @Param("threadId") UUID threadId,
      @Param("accountId") UUID accountId,
      @Param("since") Instant since);

  @Query(
      """
      select message from TeamChatMessage message
      where message.threadId in :threadIds
        and message.deletedAt is null
        and (
          lower(message.body) like lower(concat('%', :query, '%'))
          or lower(message.fileName) like lower(concat('%', :query, '%'))
        )
      order by message.createdAt desc, message.id desc
      """)
  List<TeamChatMessage> search(
      @Param("threadIds") List<UUID> threadIds, @Param("query") String query);
}
