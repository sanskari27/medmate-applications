package in.medmate.pharmacy.application.teamchat;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

public interface TeamChatEvents {

  void messageCreated(UUID threadId, Object message, Collection<UUID> audience);

  void messageUpdated(UUID threadId, Object message, Collection<UUID> audience);

  void messageRead(
      UUID threadId, UUID messageId, UUID accountId, Instant readAt, Collection<UUID> audience);

  void threadUpdated(UUID threadId, Collection<UUID> audience);

  void signedOut(UUID accountId);
}
